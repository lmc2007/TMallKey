import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RELEASE_WORKFLOW = ROOT / ".github/workflows/release.yml"
PATCH_WORKFLOW = ROOT / ".github/workflows/patch-tmall.yml"
LOCAL_PATCH_SCRIPT = ROOT / "tools/build-lspatched-apk.sh"


def declared(text: str, key: str) -> str:
    pattern = rf'^\s*{re.escape(key)}:\s*"?([0-9A-Za-z._/:+-]+)"?\s*$'
    matches = re.findall(pattern, text, re.MULTILINE)
    if len(matches) != 1:
        raise AssertionError(f"{key} 应恰好声明一次，实际 {len(matches)} 条：{matches}")
    return matches[0]


class PatchWorkflowSyncTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.release = RELEASE_WORKFLOW.read_text(encoding="utf-8")
        cls.patch = PATCH_WORKFLOW.read_text(encoding="utf-8")

    def test_tmall_version_matches_release_workflow(self):
        release_version = declared(self.release, "TMALL_VERSION")
        self.assertEqual(declared(self.patch, "DEFAULT_TMALL_VERSION"), release_version)
        self.assertEqual(
            declared(self.release, "TMALL_ORIGINAL_ASSET"),
            f"tmcampus-{release_version}-original.apk",
        )

    def test_lspatch_toolchain_matches_release_workflow(self):
        for key in ("LSPATCH_JAR", "LSPATCH_SHA256", "LSPATCH_URL", "EXPECTED_LSPATCH_CERT_SHA256"):
            with self.subTest(key=key):
                self.assertEqual(declared(self.patch, key), declared(self.release, key))

    def test_lspatch_sha_matches_local_build_script(self):
        match = re.search(r'WANT_SHA="([0-9a-f]{64})"', LOCAL_PATCH_SCRIPT.read_text(encoding="utf-8"))
        self.assertIsNotNone(match)
        self.assertEqual(match.group(1), declared(self.patch, "LSPATCH_SHA256"))


if __name__ == "__main__":
    unittest.main()
