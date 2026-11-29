RELIC VOICE FILES — ADD YOUR .OGG FILES HERE
============================================

The ten relic voice sound events in assets/duality/sounds.json each reference a
file in this directory. None of them is shipped, so today each event plays only
its quiet vanilla accent layer. Drop a file in here and the voice appears on top
of that accent with no code or JSON change.

Each .ogg corresponds to one voice tone:

  voice_first.ogg      First equip: "..."
  voice_curious.ogg    Curious: "Interesting.", "It begins.", affinity 25%
  voice_ancient.ogg    Ancient: "This place remembers.", End dimension
  voice_warm.ogg       Warm: "You have grown.", affinity 50-75%, victories
  voice_dark.ogg       Dark: "The Darkness consumes.", Nether, storms
  voice_light.ogg      Light: "Balance.", sunrise
  voice_break.ogg      Break: "The two become one.", Equinox Slash
  voice_death.ogg      Death: "Stand.", "Again.", "Do not fear failure."
  voice_victory.ogg    Victory: "Well done.", boss kills, combos
  voice_overload.ogg   Overload: "Too much Light.", warnings

HOW TO CREATE
-------------
1. Record a voice (phone, mic, Audacity), or generate one with TTS
   (ttsmaker.com, ttsfree.com, ElevenLabs).
2. Export as .ogg (mono, any sample rate).
3. Place the file here under the EXACT name above.
4. Rebuild: ./gradlew build

To generate placeholder test tones instead of real lines:
   ffmpeg -f lavfi -i "sine=frequency=330:duration=2:sample_rate=44100" \
          -af "volume=0.3" -c:a libvorbis voice_curious.ogg

TIP: use a deep, slow, ancient voice, with reverb if you can. The relic should
sound thousands of years old.

NOTE FOR MAINTAINERS
--------------------
SoundRegistryIntegrityTest lists these ten names as the only sound files the mod
is allowed to reference without shipping. Adding a voice file does not require
touching the test; adding an eleventh placeholder does, so that a sound file the
build genuinely forgot to ship cannot hide among the intentional gaps.
