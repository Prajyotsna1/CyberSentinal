# CyberSentinel launch film

The [launch-video skill](https://github.com/SiddDevZ/launch-video-skill/tree/5c9de60baca51136548053dd3eb51c107647adef) renders this seven-second introduction. The shield stays in place as the courier parcel, messages, UPI requests, QR pattern, call and voice note change around it. All five illustrations are original. The QR pattern is decorative. The sound is the skill’s glass tick. No music is used.

## Rebuild

Use Node 20+, Chrome and FFmpeg with libwebp. Set FILM to the absolute path of skills/launch-video/scripts/film.mjs in a checkout of the linked revision. Install its script dependencies with npm ci in the skill’s scripts directory. From this directory, run the following.

```sh
mkdir -p out
node "$FILM" check .
node "$FILM" sheet .
node "$FILM" render .
ffmpeg -i out/film.mp4 -an -vf 'fps=15,scale=640:640' -loop 1 -quality 87 -c:v libwebp_anim out/sentinel_intro.webp
```

The shot timings live in film.json. The app uses the silent WebP under app/src/main/res/drawable-nodpi. The MP4 includes sound. To regenerate the launcher and in-app crest from the same transparent source, use the following command with libwebp.

```sh
cwebp -q 94 -m 5 -resize 768 768 mark.png -o out/sentinel_crystal.webp
```

The Plus Jakarta Sans font is covered by the license in fonts. The generation prompts for mark.png are in shield-prompt.txt.
