# Signing key (Liqa)

Stable app-signing key: EC P-256, alias `liqa`, valid to 2054. The private key and password are NOT in this
bundle. The public certificate is: `liqa-release-cert.pem`.

Certificate fingerprints (use SHA-1 when registering an Android OAuth client):
  SHA-1   5A:0C:23:F0:8B:82:B9:3C:D8:C1:FA:ED:91:D9:33:44:5C:B0:55:4B
  SHA-256 87:08:D5:C0:F8:11:1B:98:0E:4B:18:F0:E9:DE:63:44:70:66:0D:BE:86:66:6C:00:FC:1E:7B:C0:C4:F3:C5:7F

Where the secrets live: the owner's Instinct vault, items `liqa-signing-key-pkcs8-b64` (PKCS8 private key,
base64) and `liqa-keystore-password`. If you hold the same values from another backup, rebuild the keystore:

  openssl pkcs12 -export -inkey <(base64 -d key.b64 | openssl pkcs8 -inform DER -nocrypt) \
      -in liqa-release-cert.pem -name liqa -passout file:pass.txt -out liqa-release.p12

Build signed with it (never commit these files):
  LIQA_KS=/path/liqa-release.p12 LIQA_KS_PASS_FILE=/path/pass.txt ./gradlew assembleDebug
Verify: apksigner verify --print-certs app-arm64-v8a-debug.apk  -> SHA-1 above.

## 2026-12-31: new key for 0.9.1 and after

The stable EC key above signed every build up to 0.9.0 (`merhaba-0.9.0-43-arm64.apk`, cert SHA-1
`5A:0C:23:F0:8B:82:B9:3C:D8:C1:FA:ED:91:D9:33:44:5C:B0:55:4B`), but its keystore password is no longer
available to the build machine, so 0.9.1 is signed with a new key and every later build follows it.

- Keystore: `marhaba-release.p12`, PKCS12, alias `liqa`, EC P-256, SHA256withECDSA, valid to 2056-12-23.
- Cert SHA-1: `CC:3B:85:16:19:71:2C:AA:F9:AD:6C:2E:E0:3B:BC:9E:C1:DF:98:35`
- Cert SHA-256: `E0:56:47:71:D5:20:35:BB:50:57:C8:17:FB:3A:55:69:C0:41:4F:9F:DB:6B:1D:2F:3E:2D:A1:B0:6B:E5:40:79`
- Where it lives: the Drive folder `marhaba-signing/` on apps.novyra, holding the keystore and a file
  with its password. The password is deliberately not in this repo.

Because the signing identity changed, 0.9.0 must be uninstalled once before installing 0.9.1. Builds
from 0.9.1 on update in place.
