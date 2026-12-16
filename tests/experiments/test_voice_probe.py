"""Offline checks for experiment safety; no real credentials or API calls."""
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import urllib.error

import voice_probe
import draft_audio_references
import score_audio_wer


class ProbeSafetyTest(unittest.TestCase):
    def test_wer_requires_every_reference_verified_and_rejects_placeholders(self):
        samples = [{"file": f"sample-{i}.mp3", "reference": "I go yesterday",
                    "referenceVerified": True} for i in range(5)]
        score_audio_wer.require_verified(samples)
        samples[4]["referenceVerified"] = False
        with self.assertRaisesRegex(SystemExit, "all 5"):
            score_audio_wer.require_verified(samples)
        samples[4]["referenceVerified"] = True
        samples[4]["reference"] = "câu bạn nói trong file 5"
        with self.assertRaisesRegex(SystemExit, "all 5"):
            score_audio_wer.require_verified(samples)

    def test_draft_does_not_replace_reference_or_mark_verified(self):
        with tempfile.TemporaryDirectory() as directory:
            manifest = Path(directory) / "manifest.json"
            manifest.write_text(json.dumps([{"file": "sample-01.mp3", "reference": "original value",
                                              "referenceVerified": True}]), encoding="utf-8")
            draft_audio_references.store_draft(manifest, "sample-01.mp3", "I go yesterday")
            sample = json.loads(manifest.read_text(encoding="utf-8"))[0]
            self.assertEqual("original value", sample["reference"])
            self.assertEqual("I go yesterday", sample["referenceDraft"])
            self.assertIs(sample["referenceVerified"], False)

    def test_missing_audio_stops_before_credentials_or_network(self):
        with tempfile.TemporaryDirectory() as directory:
            with patch.object(voice_probe, "ROOT", Path(directory)), \
                    patch.object(voice_probe, "settings") as settings, \
                    patch.object(voice_probe.urllib.request, "urlopen") as network:
                with self.assertRaisesRegex(SystemExit, "missing 5 learner recordings"):
                    voice_probe.run("audio")
                settings.assert_not_called()
                network.assert_not_called()

    def test_error_echo_key_is_redacted_and_request_uses_header(self):
        key = "fake-secret-for-test"
        response = json.dumps({"error": {"message": key}}).encode()
        error = urllib.error.HTTPError("https://example.test", 429, "quota", {}, io.BytesIO(response))
        with patch.object(voice_probe.urllib.request, "urlopen", side_effect=error) as network:
            meta, result = voice_probe.call("https://example.test/models/test:generateContent", key, {"text": "hello"})
        request = network.call_args.args[0]
        self.assertNotIn(key, request.full_url)
        self.assertEqual(key, request.get_header("X-goog-api-key"))
        self.assertEqual(429, meta["status"])
        self.assertNotIn(key, json.dumps(result))
        self.assertNotIn(key, json.dumps(meta))
        self.assertEqual(len(request.data), meta["request_body_bytes"])


if __name__ == "__main__":
    unittest.main()
