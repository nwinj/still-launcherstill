# Security and release verification

Use the repository's **Releases** page for APKs. Check the filename, version and signature. A checksum helps identify a file. A checksum copied from the same compromised source would offer limited protection.

## Still 1.6

- Android package `dev.still.home`, version code 7
- APK SHA-256 `5ebad743b9c2212157e35f0659902e71b91e4d2e00257997ba2238b1230f1c54`
- Signing certificate SHA-256 `9a351a5e8e2fa4bc999ad127825b021b464106177aa4ab826c7e8427cdbfd5f8`

On Windows, run `Get-FileHash .\Still-1.6.apk -Algorithm SHA256` in PowerShell. On macOS use `shasum -a 256 Still-1.6.apk`. On Linux use `sha256sum Still-1.6.apk`. Compare the result above.

With Android SDK Build Tools on your path, check the signature and permissions.

```sh
apksigner verify --print-certs Still-1.6.apk
aapt dump permissions Still-1.6.apk
```

A signature identifies a signing key. It cannot guarantee software safety. The release signing key is private and is unnecessary for development.

## Reporting a concern

Use **Security → Report a vulnerability** if the repository has private reporting enabled. Otherwise ask for a private reporting channel without posting sensitive details publicly. Never attach real notes, account information, signing keys or screen contents from personal apps.
