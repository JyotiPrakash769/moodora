"""VibeAI service. Internal only: the Spring Boot backend is its sole caller."""
from fastapi import FastAPI

from . import llm, rules
from .schema import InterpretRequest, MoodInterpretation

app = FastAPI(title="VibeAI", version="0.1.0")


@app.get("/health")
async def health() -> dict:
    return {"status": "ok", "model": llm.MODEL, "llm_available": await llm.available()}


@app.post("/v1/interpret", response_model=MoodInterpretation)
async def interpret(req: InterpretRequest) -> MoodInterpretation:
    # Request text is never logged or stored here (spec §17).
    return await llm.interpret(req.text) or rules.interpret(req.text)
