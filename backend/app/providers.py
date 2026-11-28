"""Optional read-only classification after the local parser cannot interpret typed text."""
import json
import os
from dataclasses import dataclass
from typing import Literal
from urllib.error import HTTPError
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener

from pydantic import BaseModel, ConfigDict

from .parser import money, normalized, product_match


class Route(BaseModel):
    model_config = ConfigDict(extra="forbid")
    intent: Literal["unknown", "briefing", "stock", "suppliers", "plan"]


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, request, fp, code, message, headers, newurl):
        raise HTTPError(request.full_url, code, "Provider redirects are disabled", headers, fp)


def exchange(url, headers, payload):
    request = Request(url, data=json.dumps(payload).encode(), headers=headers, method="POST")
    with build_opener(NoRedirect).open(request, timeout=3) as response:
        return json.loads(response.read(16384))


@dataclass(frozen=True)
class CompatibleProvider:
    endpoint: str
    model: str
    key: str

    def suggest_query(self, transcript, aliases):
        payload = {
            "model": self.model,
            "messages": [
                {"role":"system", "content":(
                    'Classify this shopkeeper query. Return a JSON object with an "intent" chosen from '
                    '"briefing", "stock", "suppliers", "plan", "unknown". Use "unknown" for any request '
                    'to create, change or confirm a record. Output only the JSON object.'
                )},
                {"role":"user", "content":transcript},
            ],
            "response_format":{"type":"json_object"},
            "max_completion_tokens":120,
        }
        headers = {"Content-Type":"application/json"}
        if self.key:
            headers["Authorization"] = "Bearer " + self.key
        try:
            response = exchange(self.endpoint, headers, payload)
            classified = Route.model_validate_json(response["choices"][0]["message"]["content"])
        except (OSError, ValueError, TypeError, KeyError, IndexError):
            return None
        if classified.intent == "unknown":
            return None
        # The provider can classify a question. Product matches and amounts always come from local rules.
        text = normalized(transcript)
        result = {"type":classified.intent, **product_match(text, aliases)}
        if classified.intent == "plan":
            result["budget"] = money(text)
        return result


def configured_provider():
    base = os.getenv("KADAI_AI_BASE_URL", "").strip().rstrip("/")
    model = os.getenv("KADAI_AI_MODEL", "").strip()
    if not base or not model:
        return None
    try:
        url = urlsplit(base)
    except ValueError:
        return None
    local = url.hostname in {"localhost", "127.0.0.1", "::1", "host.docker.internal"}
    if (url.scheme != "https" and not (url.scheme == "http" and local)
            or not url.hostname or url.username or url.password or url.query or url.fragment):
        return None
    return CompatibleProvider(base+"/chat/completions", model, os.getenv("KADAI_AI_API_KEY", ""))
