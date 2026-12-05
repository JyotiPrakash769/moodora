"""VibeAI service. Internal only: the Spring Boot backend is its sole caller."""
from fastapi import FastAPI, HTTPException

from . import llm, merge, rules
from .schema import (EmbedRequest, EmbedResponse, ExplainRequest, ExplainResponse, InterpretRequest,
                     MoodInterpretation, ProfileResponse, TitleFacts)

app = FastAPI(title="VibeAI", version="0.2.0")


@app.get("/health")
async def health() -> dict:
    return {"status": "ok", "model": llm.MODEL, "embed_model": llm.EMBED_MODEL, "llm_available": await llm.available()}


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
