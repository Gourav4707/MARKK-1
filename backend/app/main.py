from __future__ import annotations

import os
import time
from collections import defaultdict
from typing import List, Optional

from fastapi import Depends, FastAPI, Header, HTTPException, Request, status
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

# Optional FastAPI backend gateway scaffold for FRIDAY AI.
# Note: The Android app uses Firebase AI Logic (zero API key in APK) directly.
# Deploy this FastAPI backend separately when you want custom server-side auth,
# memory sync, or multi-device rate limiting.

app = FastAPI(title="FRIDAY AI Secure Gateway", version="1.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=os.getenv("ALLOWED_ORIGINS", "https://localhost").split(","),
    allow_credentials=False,
    allow_methods=["POST", "GET"],
    allow_headers=["Authorization", "Content-Type"],
)

# Simple in-memory rate limiter (replace with Redis in production)
RATE_LIMIT_PER_MINUTE = int(os.getenv("RATE_LIMIT_PER_MINUTE", "30"))
_buckets: dict[str, list[float]] = defaultdict(list)


def verify_bearer_token(authorization: Optional[str] = Header(default=None)) -> str:
    expected = os.getenv("FRIDAY_GATEWAY_TOKEN", "")
    if not expected:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Server authentication token is not configured.",
        )
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Missing bearer token.")
    token = authorization.removeprefix("Bearer ").strip()
    if token != expected:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Invalid bearer token.")
    return token


def check_rate_limit(request: Request) -> None:
    client_ip = request.client.host if request.client else "unknown"
    now = time.time()
    recent = [t for t in _buckets[client_ip] if now - t < 60.0]
    if len(recent) >= RATE_LIMIT_PER_MINUTE:
        raise HTTPException(status_code=status.HTTP_429_TOO_MANY_REQUESTS, detail="Rate limit exceeded.")
    recent.append(now)
    _buckets[client_ip] = recent


class ChatRequest(BaseModel):
    prompt: str = Field(..., min_length=1, max_length=8000)
    language: str = Field(default="en-IN", max_length=16)
    memories: List[str] = Field(default_factory=list, max_length=25)


class ChatResponse(BaseModel):
    reply: str
    model_used: str
    server_validated_tools: List[dict] = Field(default_factory=list)


@app.get("/health")
def health():
    return {"status": "ok", "service": "friday-ai-gateway"}


@app.post("/v1/chat", response_model=ChatResponse, dependencies=[Depends(check_rate_limit)])
def chat(req: ChatRequest, _token: str = Depends(verify_bearer_token)):
    # Tool calls are NEVER executed remotely — returned as schemas for independent Android client validation.
    api_key = os.getenv("GEMINI_API_KEY", "")
    if not api_key:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="GEMINI_API_KEY is not configured in server environment.",
        )
    return ChatResponse(
        reply="Gateway validated request. Wire google-genai SDK client here to forward to Gemini.",
        model_used="gemini-2.5-flash-gateway-placeholder",
        server_validated_tools=[],
    )
