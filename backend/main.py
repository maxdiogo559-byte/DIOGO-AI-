import os
import asyncio
from typing import Optional

import httpx
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

app = FastAPI(title="Veloce AI Cloud", version="1.1.0")
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)

# ZeroGPU: ID público do Space no formato "usuario/nome-do-space".
HF_SPACE_ID = os.getenv("HF_SPACE_ID", "").strip()
HF_TOKEN = os.getenv("HF_TOKEN", "").strip()

# Compatibilidade com o provedor OpenAI-compatible anterior.
AI_BASE_URL = os.getenv("AI_BASE_URL", "").rstrip("/")
AI_MODEL = os.getenv("AI_MODEL", "Qwen/Qwen2.5-7B-Instruct")
AI_API_KEY = os.getenv("AI_API_KEY", "")


class ChatRequest(BaseModel):
    message: str
    history: Optional[list[dict]] = None


def build_prompt(body: ChatRequest) -> str:
    parts = [
        "Você é o Veloce AI. Responda em português brasileiro, com clareza, "
        "sem inventar capacidades ou resultados."
    ]
    if body.history:
        for item in body.history[-10:]:
            role = str(item.get("role", "user")).lower()
            content = str(item.get("content", "")).strip()
            if content and role in ("user", "assistant"):
                label = "Usuário" if role == "user" else "Veloce AI"
                parts.append(f"{label}: {content[:4000]}")
    parts.append(f"Usuário: {body.message.strip()[:4000]}")
    parts.append("Veloce AI:")
    return "\n\n".join(parts)


def call_huggingface_space(prompt: str) -> str:
    # Import tardio para manter o backend leve quando o Space não estiver configurado.
    from gradio_client import Client

    client = Client(HF_SPACE_ID, token=HF_TOKEN or None, verbose=False)
    result = client.predict(prompt, api_name="/chat")
    if isinstance(result, (list, tuple)) and result:
        result = result[0]
    if not isinstance(result, str) or not result.strip():
        raise RuntimeError("O Space retornou uma resposta vazia.")
    return result.strip()


@app.get("/health")
async def health():
    return {
        "ok": True,
        "service": "Veloce AI Cloud",
        "provider": "huggingface-zerogpu" if HF_SPACE_ID else ("openai-compatible" if AI_BASE_URL else None),
        "model_configured": bool(HF_SPACE_ID or AI_BASE_URL),
    }


@app.post("/api/chat")
async def chat(body: ChatRequest):
    if not body.message.strip():
        raise HTTPException(400, "Digite uma mensagem.")

    if HF_SPACE_ID:
        try:
            answer = await asyncio.wait_for(
                asyncio.to_thread(call_huggingface_space, build_prompt(body)),
                timeout=180,
            )
            return {"answer": answer, "model": "Qwen/Qwen2.5-1.5B-Instruct", "provider": "Hugging Face ZeroGPU"}
        except asyncio.TimeoutError:
            raise HTTPException(504, "O modelo demorou demais. Tente novamente.")
        except Exception as exc:
            # Não expõe tokens nem detalhes internos do servidor ao aplicativo.
            message = str(exc).lower()
            if "queue" in message or "timeout" in message:
                raise HTTPException(503, "O ZeroGPU está ocupado ou na fila. Tente novamente em instantes.")
            raise HTTPException(502, "Não foi possível obter resposta do Space do Hugging Face.")

    if not AI_BASE_URL:
        raise HTTPException(503, "Núcleo de IA ainda não conectado. Configure HF_SPACE_ID para ZeroGPU.")

    messages = [{"role": "system", "content": "Você é o Veloce AI. Responda em português brasileiro, com clareza."}]
    if body.history:
        messages.extend(body.history[-12:])
    messages.append({"role": "user", "content": body.message})
    headers = {"Content-Type": "application/json"}
    if AI_API_KEY:
        headers["Authorization"] = f"Bearer {AI_API_KEY}"
    try:
        async with httpx.AsyncClient(timeout=90) as client:
            response = await client.post(
                f"{AI_BASE_URL}/chat/completions",
                headers=headers,
                json={"model": AI_MODEL, "messages": messages, "temperature": 0.7},
            )
            response.raise_for_status()
            data = response.json()
        answer = data["choices"][0]["message"]["content"]
        return {"answer": answer, "model": AI_MODEL, "provider": "OpenAI-compatible"}
    except httpx.HTTPStatusError as exc:
        raise HTTPException(502, f"Provedor de IA retornou HTTP {exc.response.status_code}.")
    except (httpx.HTTPError, KeyError, IndexError, ValueError):
        raise HTTPException(502, "Não foi possível obter resposta do provedor de IA.")
