# Authored MP4 storage control

`../assets/authored-gray-control.mp4` is generated locally from a constant gray
64x64 source at 10 samples/s for one second, MPEG-4 Part 2 in an MP4 container,
without audio. It contains no camera input, downloaded image, personal media or
third-party artistic content. It is a container/storage fixture, not camera or
codec quality evidence. Test assets are outside the production APK.

SHA-256: `70f75dd5a34db9a5cb3ead9fd5de5ae0d336c10c83330bddba5307ec818e9726`.

Generation used the already installed FFmpeg:

```text
ffmpeg -f lavfi -i color=c=gray:s=64x64:r=10:d=1 -c:v mpeg4 -q:v 5 -an -movflags +faststart authored-gray-control.mp4
```

The large-container test appends a legal 16MiB `free` box using a 64KiB buffer.
Padding is not image detail, higher resolution, or photographic performance.

`ExportFixtureProvider` exists only in the instrumentation APK and stores UUID-named
controls in that APK's own cache. All data operations verify the caller's signing
certificate; arbitrary paths and unrelated files are rejected. It exposes a
controlled document URI and seekable descriptor for storage tests, not a full SAF
picker or a claim that external document providers behave identically. The camera
APKs contain neither this provider nor its manifest registration. A retained-media
FileProvider is an origin, never an export destination.
