"""VibeAI service. Internal only: the Spring Boot backend is its sole caller."""
from fastapi import FastAPI, HTTPException, Request

from . import llm, merge, rules, speech
from .schema import (EmbedRequest, EmbedResponse, ExplainRequest, ExplainResponse, InterpretRequest,
                     MoodInterpretation, ProfileResponse, TitleFacts)

app = FastAPI(title="VibeAI", version="0.3.0")


@app.on_event("startup")
async def warm_speech() -> None:
    # Fetch and load the Whisper model in the background so the first voice request isn't slow.
    import asyncio
    async def load():
        try:
            await asyncio.to_thread(speech._load)
        except Exception as e:  # offline: the first request retries
            speech.log.warning("whisper model not loaded yet: %s", type(e).__name__)
    asyncio.get_running_loop().create_task(load())


@app.get("/health")
async def health() -> dict:
    return {"status": "ok", "model": llm.MODEL, "embed_model": llm.EMBED_MODEL, "llm_available": await llm.available(),
            "speech_model": f"whisper-{speech.MODEL}", "speech_ready": speech._model is not None}


@app.post("/v1/interpret", response_model=MoodInterpretation)
async def interpret(req: InterpretRequest) -> MoodInterpretation:
    # Request text is never logged or stored here (spec §17).
    by_rules = rules.interpret(req.text)
    by_model = await llm.interpret(req.text)
    return merge.combine(by_model, by_rules, req.text) if by_model else by_rules


@app.post("/v1/embed", response_model=EmbedResponse)
async def embed(req: EmbedRequest) -> EmbedResponse:
    vectors = await llm.embed(req.texts)
    if not vectors:
        raise HTTPException(503, "Embedding model unavailable")
    return EmbedResponse(model=llm.EMBED_MODEL, dims=len(vectors[0]), vectors=vectors)


@app.post("/v1/profile", response_model=ProfileResponse)
async def profile(t: TitleFacts) -> ProfileResponse:
    scores = await llm.profile(t)
    if not scores:
        raise HTTPException(503, "Language model unavailable or gave no usable answer")
    return ProfileResponse(scores=scores, model=llm.MODEL)


@app.post("/v1/explain", response_model=ExplainResponse)
async def explain(req: ExplainRequest) -> ExplainResponse:
    # Missing ids are fine: the backend keeps its own template explanation for those.
    return ExplainResponse(explanations=await llm.explain(req.want, req.items), model=llm.MODEL)


@app.post("/v1/transcribe")
async def transcribe(request: Request) -> dict:
    """Body: a WAV recording (≤ 30 s). The audio is never written anywhere."""
    data = await request.body()
    if len(data) > 4_000_000:
        raise HTTPException(413, "Recording too large")
    try:
        text = await speech.transcribe(data)
    except speech.SpeechError as e:
        raise HTTPException(422, str(e)) from e
    except Exception as e:  # model missing or failed to load
        speech.log.warning("transcription unavailable: %s", type(e).__name__)
        raise HTTPException(503, "Speech recognition unavailable") from e
    return {"text": text, "model": f"whisper-{speech.MODEL}"}
