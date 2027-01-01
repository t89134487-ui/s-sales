# s-sales

GitHub Actions builds an optimized, signed release APK. Pushes to `main`
publish it as a public GitHub Release; the workflow summary prints the latest
APK link and a ghproxy link. The release uses the same test signing key for
every build, so a later APK can update an earlier one without uninstalling it.
The keystore and its password are intentionally public test credentials;
anyone with the repository can sign an APK that Android will accept as an
update. Do not use this key for production or any app whose signing identity
needs to be trusted.

Discounted products are read from S-kaupat's GraphQL product API rather than
scraping the bot-protected HTML search page. This is an unofficial API and may
change without notice.

Older builds used a newly generated signing key each time, so Android will
reject this stable-key build as an update to an older installation. Uninstall
that older app once, then install the new APK; later builds can update it
normally. Uninstalling removes the app's local data.
