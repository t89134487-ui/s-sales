# s-sales

GitHub Actions builds an optimized, signed release APK only. The workflow
uses the same test signing key for every build, so a later APK can update an
earlier one without uninstalling it. The keystore and its password are
intentionally public test credentials; anyone with the repository can sign an
APK that Android will accept as an update. Do not use this key for production
or any app whose signing identity needs to be trusted.
