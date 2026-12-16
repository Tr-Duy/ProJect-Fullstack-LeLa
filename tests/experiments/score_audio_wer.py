"""WER only after ALL five human references are verified; no network calls.

python tests/experiments/score_audio_wer.py
Output stays in ignored private-results/wer.json.
"""
import hashlib
import json
import re

from voice_probe import OUT, ROOT


def require_verified(samples):
    if len(samples) != 5 or len({s.get("file") for s in samples}) != 5:
        raise SystemExit("STOP WER: exactly 5 distinct samples required")
    for sample in samples:
        reference = sample.get("reference")
        if (sample.get("referenceVerified") is not True or not isinstance(reference, str)
                or not reference.strip() or "câu bạn nói trong file" in reference.casefold()):
            raise SystemExit("STOP WER: all 5 samples need human reference and referenceVerified=true")


def words(text):
    # Case/punctuation normalization only; no grammar fixes or contraction expansion.
    return re.findall(r"[a-z0-9]+(?:'[a-z0-9]+)*", text.casefold().replace("’", "'"))


def distance(left, right):
    previous = list(range(len(right) + 1))
    for i, a in enumerate(left, 1):
        current = [i]
        for j, b in enumerate(right, 1):
            current.append(min(current[-1] + 1, previous[j] + 1, previous[j-1] + (a != b)))
        previous = current
    return previous[-1]


def transcript(row):
    if row["status"] != 200:
        return None
    text = "".join(p.get("text", "") for c in row.get("candidates") or []
                   for p in c.get("content", {}).get("parts", []) if not p.get("thought"))
    try:
        return json.loads(text).get("transcript")
    except (json.JSONDecodeError, AttributeError):
        return None


def run():
    manifest = ROOT / "tests/audio/manifest.json"
    samples = json.loads(manifest.read_text(encoding="utf-8-sig"))
    require_verified(samples)  # Do not read results or calculate WER before this gate.
    references = {s["file"]: s["reference"] for s in samples}
    hashes = {}
    for name in references:
        path = (manifest.parent / name).resolve()
        if path.parent != manifest.parent.resolve():
            raise SystemExit("STOP WER: audio path outside tests/audio")
        hashes[name] = hashlib.sha256(path.read_bytes()).hexdigest()
    data = json.loads((OUT / "audio.json").read_text(encoding="utf-8"))
    rows = []
    for row in data["rows"]:
        if row["sample"] not in hashes or row.get("audio_sha256") != hashes[row["sample"]]:
            raise SystemExit("STOP WER: audio changed since experiment")
        hypothesis = transcript(row)
        reference_words = words(references[row["sample"]])
        if not reference_words:
            raise SystemExit("STOP WER: reference has no English words")
        edits = distance(reference_words, words(hypothesis)) if hypothesis is not None else None
        rows.append({"sample": row["sample"], "repeat": row["repeat"], "status": row["status"],
                     "edits": edits, "reference_words": len(reference_words),
                     "wer": edits / len(reference_words) if edits is not None else None})
    (OUT / "wer.json").write_text(json.dumps({"rows": rows}, indent=2), encoding="utf-8")
    print("WER saved privately; HTTP errors have null WER, not a successful transcript.")


if __name__ == "__main__":
    run()
