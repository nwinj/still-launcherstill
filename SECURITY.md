# Security and release verification

Use the repository's **Releases** page for APKs. Check the filename, version and signature. A checksum helps identify a file. A checksum copied from the same compromised source would offer limited protection.

## Still 1.7

- Android package `dev.still.home`, version code 8
- APK SHA-256 `0591fac3a160cc1f5afb0e57a381694df027c8dc8ea851b6e127a10bd3224807`
- Signing certificate SHA-256 `9a351a5e8e2fa4bc999ad127825b021b464106177aa4ab826c7e8427cdbfd5f8`

On Windows, run `Get-FileHash .\Still-1.7.apk -Algorithm SHA256` in PowerShell. On macOS use `shasum -a 256 Still-1.7.apk`. On Linux use `sha256sum Still-1.7.apk`. Compare the result above.

With Android SDK Build Tools on your path, check the signature and permissions.

```sh
apksigner verify --print-certs Still-1.7.apk
aapt dump permissions Still-1.7.apk
```

A signature identifies a signing key. It cannot guarantee software safety. The release signing key is private and is unnecessary for development.

## Reporting a concern

Use **Security → Report a vulnerability** if the repository has private reporting enabled. Otherwise ask for a private reporting channel without posting sensitive details publicly. Never attach real notes, account information, signing keys or screen contents from personal apps.
