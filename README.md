# s-sales

The GitHub Actions release APK is signed using a dedicated Android keystore.
Configure these repository Actions secrets before running the workflow:

- `ANDROID_KEYSTORE_BASE64`: base64-encoded keystore file
- `ANDROID_KEYSTORE_PASSWORD`: keystore password
- `ANDROID_KEY_ALIAS`: signing key alias
- `ANDROID_KEY_PASSWORD`: signing key password

The release build fails if any signing secret is missing; the private key is
never stored in the repository.
