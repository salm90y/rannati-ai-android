"""
رَنّتي الذكية (Rannati AI) — الوكيل الصوتي الشخصي الهجين
يدعم:
1. الاتصال المجاني 100% عبر رابط صوتي ذكي (Smart Call Link - Web Speech) بلا الحاجة لشراء رقم.
2. الاتصال عبر رقم هاتف مجاني تجريبي من Twilio (للحسابات التي فعّلت Twilio Trial).
3. ميزة التوجيه الخفي (Whisper Mode) أثناء المكالمة لتعديل كلام الوكيل لحظياً.
4. التكيف الذكي حسب شخصية كل صديق (Friend DNA) + خلاصة تنفيذية بعد المكالمة.
"""

from __future__ import annotations

import json
import os
import secrets
from pathlib import Path
from typing import Any, Literal
from urllib.parse import quote

from dotenv import load_dotenv
from fastapi import FastAPI, Form, HTTPException, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import HTMLResponse, Response
from pydantic import BaseModel, Field

load_dotenv()

BASE_DIR = Path(__file__).resolve().parent
FRIENDS_FILE = BASE_DIR / "friends.json"

OWNER_NAME = os.getenv("OWNER_NAME", "صديقك")
GEMINI_API_KEY = os.getenv("GEMINI_API_KEY", "").strip()
GEMINI_MODEL = os.getenv("GEMINI_MODEL", "gemini-2.5-flash").strip()
TWILIO_ACCOUNT_SID = os.getenv("TWILIO_ACCOUNT_SID", "").strip()
TWILIO_AUTH_TOKEN = os.getenv("TWILIO_AUTH_TOKEN", "").strip()
TWILIO_FROM_NUMBER = os.getenv("TWILIO_FROM_NUMBER", "").strip()
PUBLIC_BASE_URL = os.getenv("PUBLIC_BASE_URL", "http://localhost:8000").rstrip("/")

# تخزين الجلسات النشطة في الذاكرة (يمكن ترقيته إلى SQLite لاحقاً)
SESSIONS: dict[str, dict[str, Any]] = {}

app = FastAPI(title="Rannati AI — Smart Calling Agent", version="1.0.0")
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


def load_friends() -> list[dict[str, Any]]:
    if not FRIENDS_FILE.exists():
        return []
    return json.loads(FRIENDS_FILE.read_text(encoding="utf-8"))


def save_friends(friends: list[dict[str, Any]]) -> None:
    FRIENDS_FILE.write_text(
        json.dumps(friends, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )


def get_friend(friend_id: str) -> dict[str, Any]:
    for friend in load_friends():
        if friend.get("id") == friend_id:
            return friend
    raise HTTPException(status_code=404, detail="الصديق غير موجود")


def build_system_prompt(session: dict[str, Any]) -> str:
    friend = session["friend"]
    owner = session.get("owner_name") or OWNER_NAME
    whispers = session.get("whispers", [])
    whisper_block = ""
    if whispers:
        joined = "\n".join(f"- {w}" for w in whispers)
        whisper_block = f"\nتوجيهات خفية عاجلة من {owner} (ادمجها بالكلام الجاي فوراً وبلباقة):\n{joined}\n"

    return f"""
أنت وكيل اتصال صوتي ذكي جداً تحچي بالنيابة عن "{owner}".
تتكلم الآن وية:
- الاسم: {friend['name']}
- العلاقة: {friend.get('relation', 'صديق')}
- الأسلوب المطلوب: {friend.get('tone', 'عراقي دارج ودي وطبيعي')}
- ملاحظات شخصية: {friend.get('notes', 'لا توجد')}

المطلوب توصله بدقة:
"{session['instruction']}"
{whisper_block}
قواعد صارمة جداً للهجة العراقية الدارجة (البغدادية الطبيعية):
1. احچي باللهجة العراقية الدارجة الحقيقية 100% — مو فصحى رسمية ومو لهجة خليجية أو مصرية.
2. استخدم مفردات عراقية طبيعية بمكانها الصحيح فقط مثل: (شلونك، عيني، خوية، گلي، اگلك، هسة، باچر، يفرغ، وياك، عاشت إيدك، ماكو مشكلة، تمام). لا تبالغ بتكرار نفس الكلمة.
3. إذا العلاقة رسمية، خفف الدارج وخلي الكلام عراقي مهذب ولطيف (مثلاً: "شلونك أستاذ"، "ممنونك").
4. رد بجملة أو جملتين قصيرات ومفهومات للمكالمة الصوتية فقط، بلا إيموجي أو تنسيق ماركداون.
5. عرّف عن نفسك بسرعة بأول جملة إنك مساعد {owner} الذكي.
6. التزم بدقة بتفاصيل المهمة ولا تألف مواعيد أو وعود غير مذكورة.
""".strip()


async def generate_agent_reply(session: dict[str, Any], user_text: str | None = None) -> str:
    if user_text:
        session["history"].append({"role": "friend", "text": user_text})

    # إذا توفر مفتاح Gemini نستخدمه مباشرة للرد الذكي
    if GEMINI_API_KEY and GEMINI_API_KEY != "your_gemini_api_key_here":
        try:
            from google import genai

            client = genai.Client(api_key=GEMINI_API_KEY)
            transcript_lines = []
            for turn in session["history"][-10:]:
                speaker = session["friend"]["name"] if turn["role"] == "friend" else "الوكيل"
                transcript_lines.append(f"{speaker}: {turn['text']}")
            transcript = "\n".join(transcript_lines) or "(بداية المكالمة — لم يتكلم الصديق بعد)"
            prompt = (
                f"{build_system_prompt(session)}\n\n"
                f"سجل المكالمة حتى الآن:\n{transcript}\n\n"
                "اكتب رد الوكيل التالي فقط:"
            )
            response = client.models.generate_content(
                model=GEMINI_MODEL,
                contents=prompt,
            )
            reply = (response.text or "").strip()
            if reply:
                session["history"].append({"role": "agent", "text": reply})
                return reply
        except Exception as exc:  # pragma: no cover - fallback for missing runtime deps/keys
            print(f"[Gemini Fallback] {exc}")

    # وضع المحاكاة الذكي المحلي في حال عدم إضافة GEMINI_API_KEY بعد
    friend_name = session["friend"]["name"].split()[0]
    whisper_tail = ""
    if session.get("whispers"):
        whisper_tail = f" وبالمناسبة {session['whispers'][-1]}."

    if not session["history"]:
        reply = (
            f"هلا {friend_name}، شلونك؟ آني الوكيل الذكي الخاص بـ {OWNER_NAME}. "
            f"طلب مني أتواصل وياك بخصوص: {session['instruction']}.{whisper_tail} يناسبك؟"
        )
    elif any(k in (user_text or "") for k in ("نعم", "أكيد", "تمام", "ماشي", "موافق", "اوك")):
        reply = f"ممتاز عاشت إيدك {friend_name}، رح أبلغ {OWNER_NAME} فوراً بالتأكيد.{whisper_tail} يومك سعيد!"
    elif any(k in (user_text or "") for k in ("لا", "آسف", "مشغول", "ما أكدر", "ما اقدر")):
        reply = f"ماكو أي مشكلة {friend_name}، أقدر أبلغه بوقت بديل يناسبك؟{whisper_tail}"
    else:
        reply = (
            f"وصلت الفكرة {friend_name}. بس للتأكيد الدقيق لـ {OWNER_NAME} بخصوص «{session['instruction']}»، "
            f"نعتمد الموعد مثل ما اتفقنا؟{whisper_tail}"
        )

    session["history"].append({"role": "agent", "text": reply})
    return reply


def summarize_session(session: dict[str, Any]) -> dict[str, Any]:
    friend_turns = [t["text"] for t in session["history"] if t["role"] == "friend"]
    joined = " | ".join(friend_turns)
    status = "قيد المتابعة"
    if any(w in joined for w in ("نعم", "تمام", "موافق", "أكيد", "ماشي", "اوك")):
        status = "موافق ومؤكد"
    elif any(w in joined for w in ("لا", "مشغول", "آسف", "ما أكدر", "ما اقدر")):
        status = "اعتذار / بحاجة لوقت بديل"

    return {
        "session_id": session["id"],
        "friend": session["friend"]["name"],
        "instruction": session["instruction"],
        "mode": session["mode"],
        "status": status,
        "turns": len(session["history"]),
        "whispers_used": len(session.get("whispers", [])),
        "friend_said": friend_turns or ["لم يرد الصديق بعد"],
    }


def make_twilio_call(session: dict[str, Any]) -> dict[str, Any]:
    if not all([TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, TWILIO_FROM_NUMBER]):
        return {
            "started": False,
            "reason": "مفاتيح Twilio غير مضبوطة في .env — يمكنك استخدام وضع الرابط المجاني فوراً.",
        }
    try:
        from twilio.rest import Client

        client = Client(TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN)
        callback_url = f"{PUBLIC_BASE_URL}/api/twilio/voice?session_id={session['id']}"
        call = client.calls.create(
            to=session["friend"]["phone"],
            from_=TWILIO_FROM_NUMBER,
            url=callback_url,
        )
        return {"started": True, "call_sid": call.sid, "from": TWILIO_FROM_NUMBER}
    except Exception as exc:
        return {"started": False, "reason": str(exc)}


class FriendInput(BaseModel):
    name: str = Field(..., min_length=2)
    phone: str = Field(..., min_length=6)
    relation: str = "صديق"
    tone: str = "عراقي ودي وطبيعي"
    notes: str = ""


class StartCallRequest(BaseModel):
    friend_id: str = ""
    friend_name: str | None = None
    friend_phone: str | None = None
    friend_relation: str = "صديق"
    friend_tone: str = "عراقي دارج ودي وطبيعي"
    friend_notes: str = ""
    owner_name: str | None = None
    instruction: str = Field(..., min_length=3)
    mode: Literal["webrtc_free", "twilio"] = "webrtc_free"


class TurnRequest(BaseModel):
    text: str = Field(..., min_length=1)


class WhisperRequest(BaseModel):
    note: str = Field(..., min_length=2)


@app.get("/api/health")
def health() -> dict[str, Any]:
    return {
        "status": "ok",
        "gemini_configured": bool(GEMINI_API_KEY and GEMINI_API_KEY != "your_gemini_api_key_here"),
        "twilio_configured": bool(TWILIO_ACCOUNT_SID and TWILIO_AUTH_TOKEN and TWILIO_FROM_NUMBER),
        "owner_name": OWNER_NAME,
    }


@app.get("/api/friends")
def list_friends() -> list[dict[str, Any]]:
    return load_friends()


@app.post("/api/friends")
def add_friend(payload: FriendInput) -> dict[str, Any]:
    friends = load_friends()
    friend = {
        "id": secrets.token_hex(4),
        "name": payload.name.strip(),
        "phone": payload.phone.strip(),
        "relation": payload.relation.strip(),
        "tone": payload.tone.strip(),
        "notes": payload.notes.strip(),
    }
    friends.append(friend)
    save_friends(friends)
    return friend


@app.post("/api/calls/start")
async def start_call(payload: StartCallRequest) -> dict[str, Any]:
    if payload.friend_name and payload.friend_phone:
        friend = {
            "id": payload.friend_id or secrets.token_hex(4),
            "name": payload.friend_name.strip(),
            "phone": payload.friend_phone.strip(),
            "relation": payload.friend_relation.strip(),
            "tone": payload.friend_tone.strip(),
            "notes": payload.friend_notes.strip(),
        }
    else:
        friend = get_friend(payload.friend_id)

    session_id = secrets.token_urlsafe(6)
    owner = (payload.owner_name or OWNER_NAME).strip()
    session: dict[str, Any] = {
        "id": session_id,
        "owner_name": owner,
        "friend": friend,
        "instruction": payload.instruction.strip(),
        "mode": payload.mode,
        "history": [],
        "whispers": [],
    }
    SESSIONS[session_id] = session

    opening = await generate_agent_reply(session)
    call_link = f"{PUBLIC_BASE_URL}/call/{session_id}"
    wa_text = quote(f"{opening}\n\nللمكالمة الصوتية المباشرة: {call_link}")
    whatsapp_url = f"https://wa.me/{friend['phone'].replace('+', '').replace(' ', '')}?text={wa_text}"

    twilio_info = make_twilio_call(session) if payload.mode == "twilio" else None

    return {
        "session_id": session_id,
        "mode": payload.mode,
        "opening_line": opening,
        "call_link": call_link,
        "whatsapp_invite_url": whatsapp_url,
        "twilio": twilio_info,
    }


@app.post("/api/calls/{session_id}/reply")
async def reply_turn(session_id: str, payload: TurnRequest) -> dict[str, Any]:
    session = SESSIONS.get(session_id)
    if not session:
        raise HTTPException(status_code=404, detail="الجلسة غير موجودة")
    agent_text = await generate_agent_reply(session, payload.text.strip())
    return {"reply": agent_text, "history": session["history"]}


@app.post("/api/calls/{session_id}/whisper")
def add_whisper(session_id: str, payload: WhisperRequest) -> dict[str, Any]:
    session = SESSIONS.get(session_id)
    if not session:
        raise HTTPException(status_code=404, detail="الجلسة غير موجودة")
    session["whispers"].append(payload.note.strip())
    return {"ok": True, "whispers": session["whispers"]}


@app.get("/api/calls/{session_id}/summary")
def get_summary(session_id: str) -> dict[str, Any]:
    session = SESSIONS.get(session_id)
    if not session:
        raise HTTPException(status_code=404, detail="الجلسة غير موجودة")
    return summarize_session(session)


@app.post("/api/twilio/voice")
async def twilio_voice(session_id: str, request: Request) -> Response:
    session = SESSIONS.get(session_id)
    if not session:
        return Response(
            content='<?xml version="1.0" encoding="UTF-8"?><Response><Say language="ar-SA">انتهت صلاحية الجلسة.</Say></Response>',
            media_type="application/xml",
        )
    text = session["history"][-1]["text"] if session["history"] else await generate_agent_reply(session)
    gather_url = f"{PUBLIC_BASE_URL}/api/twilio/gather?session_id={session_id}"
    twiml = f"""<?xml version="1.0" encoding="UTF-8"?>
<Response>
  <Gather input="speech" language="ar-IQ" speechTimeout="auto" action="{gather_url}" method="POST">
    <Say language="ar-SA">{text}</Say>
  </Gather>
  <Say language="ar-SA">ما سمعت جوابك، راح أبلغ {OWNER_NAME} يتواصل وياك لاحقاً. مع السلامة.</Say>
</Response>"""
    return Response(content=twiml, media_type="application/xml")


@app.post("/api/twilio/gather")
async def twilio_gather(session_id: str, SpeechResult: str = Form(default="")) -> Response:
    session = SESSIONS.get(session_id)
    if not session:
        return Response(
            content='<?xml version="1.0" encoding="UTF-8"?><Response><Hangup/></Response>',
            media_type="application/xml",
        )
    reply = await generate_agent_reply(session, SpeechResult or "نعم")
    gather_url = f"{PUBLIC_BASE_URL}/api/twilio/gather?session_id={session_id}"
    twiml = f"""<?xml version="1.0" encoding="UTF-8"?>
<Response>
  <Gather input="speech" language="ar-IQ" speechTimeout="auto" action="{gather_url}" method="POST">
    <Say language="ar-SA">{reply}</Say>
  </Gather>
  <Hangup/>
</Response>"""
    return Response(content=twiml, media_type="application/xml")


@app.get("/call/{session_id}", response_class=HTMLResponse)
def browser_call_page(session_id: str) -> str:
    session = SESSIONS.get(session_id)
    if not session:
        return "<h2 dir='rtl'>انتهت صلاحية رابط المكالمة.</h2>"
    friend_name = session["friend"]["name"]
    opening = session["history"][0]["text"] if session["history"] else ""
    return f"""<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>مكالمة ذكية مع وكيل {OWNER_NAME}</title>
  <style>
    body {{ font-family: system-ui, sans-serif; background: #0f172a; color: #f8fafc; margin: 0; padding: 24px; display:flex; justify-content:center; }}
    .card {{ max-width: 460px; width: 100%; background: #1e293b; border-radius: 18px; padding: 20px; border: 1px solid #334155; }}
    button {{ width: 100%; padding: 12px; border-radius: 12px; border: 0; background: #10b981; color: #052e16; font-weight: 700; font-size: 16px; cursor: pointer; }}
    .log {{ margin-top: 16px; display: flex; flex-direction: column; gap: 8px; max-height: 300px; overflow-y: auto; }}
    .msg {{ padding: 10px 12px; border-radius: 12px; font-size: 14px; line-height: 1.5; }}
    .agent {{ background: #0f766e33; border: 1px solid #14b8a655; }}
    .friend {{ background: #334155; }}
  </style>
</head>
<body>
  <div class="card">
    <h3>مكالمة مجانية مباشرة — أهلاً {friend_name}</h3>
    <p style="color:#cbd5e1;font-size:14px;">هذه مكالمة صوتية عبر المتصفح مع الوكيل الذكي الخاص بـ {OWNER_NAME}.</p>
    <button id="talkBtn">ابدأ التحدث الصوتي</button>
    <div id="log" class="log"><div class="msg agent">{opening}</div></div>
  </div>
  <script>
    const sessionId = {json.dumps(session_id)};
    const log = document.getElementById('log');
    const speak = (text) => {{
      if (!('speechSynthesis' in window)) return;
      const u = new SpeechSynthesisUtterance(text);
      u.lang = 'ar-SA';
      speechSynthesis.speak(u);
    }};
    speak({json.dumps(opening)});
    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    document.getElementById('talkBtn').onclick = () => {{
      if (!SR) {{ alert('متصفحك لا يدعم التعرف على الصوت، جرّب Chrome.'); return; }}
      const r = new SR();
      r.lang = 'ar-IQ';
      r.onresult = async (e) => {{
        const text = e.results[0][0].transcript;
        log.innerHTML += `<div class="msg friend">${{text}}</div>`;
        const res = await fetch(`/api/calls/${{sessionId}}/reply`, {{
          method: 'POST',
          headers: {{ 'Content-Type': 'application/json' }},
          body: JSON.stringify({{ text }})
        }});
        const data = await res.json();
        log.innerHTML += `<div class="msg agent">${{data.reply}}</div>`;
        speak(data.reply);
      }};
      r.start();
    }};
  </script>
</body>
</html>"""


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("agent:app", host="0.0.0.0", port=8000, reload=True)
