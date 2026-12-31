# Community banners setup

The Android feature uses a public `community-banners` Storage bucket and the `community_banners` table. It signs users in anonymously so the SQL policies can restrict each upload to the uploader's own path. Public users can read the gallery; clients cannot edit or delete other entries.

## One-time setup

1. Create a Supabase project and enable anonymous sign-ins under Authentication settings.
2. Run `community_banners.sql` in the Supabase SQL Editor.
3. Copy the Project URL and the client-side publishable key (the legacy `anon` key also works). Never use a `service_role` or secret key in the app.
4. Put those two values in `mod/java/TelegyouBannerConfig.java` as `PROJECT_URL` and `PUBLISHABLE_KEY`, then rebuild both APK variants.

The project URL and publishable key are required before uploading or loading community banners. The key is intended for client applications; the SQL policies provide access control. Anonymous sign-ins can be abused, so enable Supabase CAPTCHA protection if uploads become a target. Public bucket objects are visible to anyone with the URL. This initial version has no moderation queue or delete UI, so review what is being published before enabling this feature for a broad audience.

