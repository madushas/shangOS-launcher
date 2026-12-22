#!/usr/bin/env python3
"""The signing-certificate pin in the installers: one rule in both shell scripts, checked in PowerShell too.

The two bash installers must carry the same block (the same fingerprint and the same Cert-Check
logic), so this reads the block between the markers and runs it with real inputs. docs/setup.ps1
cannot run here without PowerShell, so its copy is checked statically.
"""
import os
import pathlib
import re
import subprocess
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
FINGERPRINT = "e3016f29f53bc0f2dc90ab43a9096d8e47af1303398ca98615e69f2598baa1b7"
BLOCK = re.compile(r"# >>> cert pin.*?\n(.*?)# <<< cert pin", re.S)


def block(name):
    text = (pathlib.Path(ROOT) / name).read_text(encoding="utf-8")
    m = BLOCK.search(text)
    assert m, name + " has no cert pin block"
    return "\n".join(line for line in m.group(1).splitlines() if not line.startswith("#"))


def cert_check(pin, actual, shell="bash"):
    code = block("shangos.sh") + '\ncert_check %s %s\necho "rc=$?"\n' % (quote(pin), quote(actual))
    run = subprocess.run([shell, "-c", code], capture_output=True, text=True)
    assert run.returncode == 0, run.stderr
    return int(re.search(r"rc=(\d+)", run.stdout).group(1))


def quote(value):
    return "'" + value.replace("'", "'\\''") + "'"


class CertPinTest(unittest.TestCase):
    def test_both_installers_carry_the_same_block(self):
        self.assertEqual(block("shangos.sh"), block("docs/setup.sh"))

    def test_the_default_is_the_known_fingerprint(self):
        self.assertIn('KNOWN_CERT_SHA256="%s"' % FINGERPRINT, block("shangos.sh"))
        self.assertIn('CERT_SHA256="${SHANGOS_CERT_SHA256:-$KNOWN_CERT_SHA256}"', block("shangos.sh"))

    def test_an_exact_match_passes(self):
        self.assertEqual(cert_check(FINGERPRINT, FINGERPRINT), 0)

    def test_colons_and_case_are_normalized(self):
        spaced = ":".join(FINGERPRINT[i:i + 2] for i in range(0, len(FINGERPRINT), 2)).upper()
        self.assertEqual(cert_check(FINGERPRINT, spaced), 0)
        self.assertEqual(cert_check(spaced, FINGERPRINT), 0)

    def test_a_different_signer_fails(self):
        self.assertEqual(cert_check(FINGERPRINT, "00" * 32), 1)

    def test_an_unreadable_certificate_is_reported(self):
        self.assertEqual(cert_check(FINGERPRINT, ""), 2)

    def test_no_pin_accepts_anything(self):
        self.assertEqual(cert_check("", "00" * 32), 0)

    def test_powershell_installer_has_the_same_rule(self):
        ps1 = (pathlib.Path(ROOT) / "docs/setup.ps1").read_text(encoding="utf-8")
        for marker in (
            "$script:KnownCertSha256 = '%s'" % FINGERPRINT,
            "function Cert-Check",
            "if ($certRc -eq 1 -or $certRc -eq 2)",
            "$env:SHANGOS_ALLOW_ANY_CERT",
            "SHANGOS_CERT_SHA256",
        ):
            self.assertIn(marker, ps1)


if __name__ == "__main__":
    unittest.main()
