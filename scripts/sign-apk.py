"""Sign one APK with the S5W2C legacy and hybrid signing identities."""

import ctypes
import getpass
import os
from pathlib import Path
import subprocess
import sys
import tempfile


PASSWORD_ENV = "S5W2C_SIGNING_PASSWORD"
KEYCHAIN_SERVICE = b"S5W2C Release Signing"


def signing_password():
    password = os.environ.get(PASSWORD_ENV)
    if password:
        return password
    if sys.platform != "darwin":
        raise RuntimeError(f"Set {PASSWORD_ENV} to unlock the signing keystore.")

    # Read the password in-process so it never appears in command arguments or Gradle logs.
    security = ctypes.CDLL("/System/Library/Frameworks/Security.framework/Security")
    find_password = security.SecKeychainFindGenericPassword
    find_password.argtypes = [
        ctypes.c_void_p, ctypes.c_uint32, ctypes.c_char_p, ctypes.c_uint32,
        ctypes.c_char_p, ctypes.POINTER(ctypes.c_uint32),
        ctypes.POINTER(ctypes.c_void_p), ctypes.c_void_p,
    ]
    free_content = security.SecKeychainItemFreeContent
    free_content.argtypes = [ctypes.c_void_p, ctypes.c_void_p]
    account = getpass.getuser().encode()
    size = ctypes.c_uint32()
    value = ctypes.c_void_p()
    result = find_password(None, len(KEYCHAIN_SERVICE), KEYCHAIN_SERVICE, len(account), account,
                           ctypes.byref(size), ctypes.byref(value), None)
    if result:
        raise RuntimeError(
            f"Could not read the S5W2C Release Signing Keychain item (OSStatus {result}). "
            f"Unlock the keychain or set {PASSWORD_ENV}."
        )
    try:
        return ctypes.string_at(value, size.value).decode()
    finally:
        free_content(None, value)


def signing_java():
    home = os.environ.get("S5W2C_SIGNING_JAVA_HOME")
    if not home and sys.platform == "darwin":
        result = subprocess.run(["/usr/libexec/java_home", "-F", "-v", "25"],
                                capture_output=True, text=True)
        if result.returncode == 0:
            home = result.stdout.strip()
    if not home:
        raise RuntimeError("Set S5W2C_SIGNING_JAVA_HOME to the JDK 25 installation directory.")
    java = Path(home) / "bin" / ("java.exe" if os.name == "nt" else "java")
    if not java.is_file():
        raise RuntimeError(f"Signing Java executable not found: {java}")
    return java


def sign_apk(keystore, apksigner, source, destination):
    environment = {**os.environ, PASSWORD_ENV: signing_password()}
    command = [str(signing_java()), "--enable-native-access=ALL-UNNAMED", "-jar", str(apksigner)]

    def run(*arguments):
        return subprocess.run([*command, *arguments], env=environment, check=True,
                              capture_output=True, text=True).stdout

    def signer(alias):
        return ["--ks", str(keystore), "--ks-key-alias", alias, "--ks-pass", f"env:{PASSWORD_ENV}"]

    destination.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix=".signing-", dir=destination.parent) as directory:
        work = Path(directory)
        rsa_lineage = work / "hybrid-rsa.lineage"
        pqc_lineage = work / "hybrid-pqc.lineage"
        for alias, lineage in (("hybrid-rsa", rsa_lineage), ("hybrid-pqc", pqc_lineage)):
            run("rotate", "--out", str(lineage),
                "--old-signer", *signer("legacy"), "--new-signer", *signer(alias))

        signed = work / destination.name
        run("sign", "--in", str(source), "--out", str(signed),
            "--v3-signing-enabled", "true", "--v4-signing-enabled", "false",
            "--hybrid-min-sdk-version", "37", *signer("legacy"),
            "--next-signer", "--hybrid-signer-role", "classical", *signer("hybrid-rsa"),
            "--signer-lineage", str(rsa_lineage),
            "--next-signer", "--hybrid-signer-role", "pqc", *signer("hybrid-pqc"),
            "--signer-lineage", str(pqc_lineage))

        verification = run("verify", "--verbose", str(signed))
        for scheme in ("v3", "v3.2"):
            expected = f"Verified using {scheme} scheme (APK Signature Scheme {scheme}): true"
            if expected not in verification:
                raise RuntimeError(f"Signed APK failed {scheme} verification: {signed.name}")
        os.replace(signed, destination)


if __name__ == "__main__":
    try:
        sign_apk(*(Path(argument).resolve() for argument in sys.argv[1:]))
    except subprocess.CalledProcessError as error:
        raise SystemExit(f"apksigner {error.cmd[4]} failed: {error.stderr.strip()}")
    except (OSError, RuntimeError) as error:
        raise SystemExit(str(error))
