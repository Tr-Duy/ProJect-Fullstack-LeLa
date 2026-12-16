"""Transcription-only drafts for human review. Never writes reference or commits.

python tests/experiments/draft_audio_references.py
"""
import base64
import argparse
import datetime
import hashlib
import json
import re

from voice_probe import BASE, OUT, ROOT, call, settings


def store_draft(manifest, filename, draft):
    # Re-read so a human edit to reference is not replaced by a stale snapshot.
    samples = json.loads(manifest.read_text(encoding="utf-8-sig"))
    sample = next(s for s in samples if s["file"] == filename)
    sample["referenceDraft"] = draft
    sample["referenceVerified"] = False
    temporary = manifest.with_suffix(".json.tmp")
    temporary.write_text(json.dumps(samples, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temporary.replace(manifest)


def run(model=None):
    manifest = ROOT / "tests/audio/manifest.json"
    samples = json.loads(manifest.read_text(encoding="utf-8-sig"))
    if len(samples) != 5:
        raise SystemExit("STOP: exactly 5 samples required")
    for sample in samples:
        path = (manifest.parent / sample["file"]).resolve()
        if path.parent != manifest.parent.resolve() or not path.is_file() or path.suffix.lower() != ".mp3":
            raise SystemExit("STOP: expected 5 local MP3 files")
    config = settings()
    key = config.get("GEMINI_API_KEY")
    if not key:
        raise SystemExit("STOP: missing API key")
    model = model or config.get("GEMINI_PRIMARY_MODEL", "gemini-3.5-flash")
    base = config.get("GEMINI_BASE_URL", BASE).rstrip("/")
    prompt = ("Transcribe only the English speech in this audio verbatim. "
              "Preserve every grammatical error, repetition, and filler. "
              "Do not correct, paraphrase, complete, or improve the speaker's words. "
              "Do not add punctuation for readability. "
              "Output only the spoken words as plain text, no commentary or feedback. "
              "For an unintelligible segment use [unclear], never invent words.")
    rows = []
    OUT.mkdir(exist_ok=True)
    for sample in samples:
        raw = (manifest.parent / sample["file"]).read_bytes()
        payload = {"contents": [{"parts": [{"text": prompt}, {"inlineData": {
            "mimeType": "audio/mp3", "data": base64.b64encode(raw).decode()}}]}],
            "generationConfig": {"responseMimeType": "text/plain", "temperature": 0}}
        meta, data = call(f"{base}/{model}:generateContent", key, payload)
        draft = "".join(p.get("text", "") for c in data.get("candidates", [])
                        for p in c.get("content", {}).get("parts", []) if not p.get("thought")).strip()
        # Some model responses add punctuation despite the prompt. Remove it only;
        # preserve words, apostrophes, repetitions, errors and capitalization.
        draft = re.sub(r'[.,!?;:"]', '', draft)
        row = {"sample": sample["file"], "model": model, "model_version": data.get("modelVersion"),
               "audio_sha256": hashlib.sha256(raw).hexdigest(), "prompt": prompt, **meta,
               "referenceDraft": draft, "referenceVerified": False}
        if meta["status"] == 200 and draft:
            store_draft(manifest, sample["file"], draft)
        rows.append(row)
        (OUT / "reference-draft.json").write_text(json.dumps({
            "measured_at_utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
            "rows": rows}, ensure_ascii=False, indent=2), encoding="utf-8")
        print(json.dumps({k: row[k] for k in ("sample", "status", "latency_ms", "referenceDraft")},
                         ensure_ascii=False), flush=True)
    return rows


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--model")
    run(parser.parse_args().model)
