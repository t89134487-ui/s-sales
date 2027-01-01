# s-sales

GitHub Actions builds an optimized, signed release APK only. The workflow
generates a temporary signing key for each build and does not require signing
secrets. Because each build has a different signing identity, uninstall the
previous APK before installing a later build; uninstalling removes the app's
local data. This is intended for one-off personal installs, not publishing or
in-place updates.
