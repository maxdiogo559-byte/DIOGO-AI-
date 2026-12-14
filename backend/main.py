import os
from typing import Optional
import httpx
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

app = FastAPI(title="Veloce AI Cloud", version="1.0.0")
app.add_middleware(CORSMiddleware, allow_origins=["*"], allow_credentials=False, allow_methods=["*"], allow_headers=["*"])

AI_BASE_URL = os.getenv("AI_BASE_URL", "").rstrip("/")
AI_MODEL = os.getenv("AI_MODEL", "Qwen/Qwen2.5-7B-Instruct")
AI_API_KEY = os.getenv("AI_API_KEY", "")

class ChatRequest(BaseModel):
    message: str
    history: Optional[list[dict]] = None

@app.get("/health")
async def health():
    return {"ok": True, "service": "Veloce AI Cloud", "model_configured": bool(AI_BASE_URL)}

@app.post("/api/chat")
async def chat(body: ChatRequest):
    if not body.message.strip():
        raise HTTPException(400, "Digite uma mensagem.")
    if not AI_BASE_URL:
        raise HTTPException(503, "Núcleo de IA ainda não conectado. Configure AI_BASE_URL no servidor cloud.")
    messages = [{"role": "system", "content": "Você é o Veloce AI. Responda em português brasileiro, com clareza."}]
    if body.history:
        messages.extend(body.history[-12:])
    messages.append({"role": "user", "content": body.message})
    headers = {"Content-Type": "application/json"}
    if AI_API_KEY:
        headers["Authorization"] = f"Bearer {AI_API_KEY}"
    try:
        async with httpx.AsyncClient(timeout=90) as client:
            response = await client.post(f"{AI_BASE_URL}/chat/completions", headers=headers, json={"model": AI_MODEL, "messages": messages, "temperature": 0.7})
            response.raise_for_status()
            data = response.json()
        answer = data["choices"][0]["message"]["content"]
        return {"answer": answer, "model": AI_MODEL}
    except httpx.HTTPStatusError as exc:
        raise HTTPException(502, f"Provedor de IA retornou HTTP {exc.response.status_code}.")
    except (httpx.HTTPError, KeyError, IndexError, ValueError):
        raise HTTPException(502, "Não foi possível obter resposta do provedor de IA.")
