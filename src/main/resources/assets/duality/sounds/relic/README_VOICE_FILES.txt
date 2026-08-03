VOICE FILES NEEDED HERE
=======================
The Duality mod looks for .ogg files in this directory.
Without them, relic voice lines will be silent.

To add voices:
1. Record or generate voice lines as .ogg files
2. Name them:
   - voice_first.ogg     (First equip: "...")
   - voice_curious.ogg   (Curious: "Interesting.")
   - voice_ancient.ogg   (Ancient: "This place remembers.")
   - voice_warm.ogg      (Warm: "You have grown.")
   - voice_dark.ogg      (Dark: "The Darkness consumes.")
   - voice_light.ogg     (Light: "Balance.")
   - voice_break.ogg     (Break: "The two become one.")
   - voice_death.ogg     (Death: "Stand.")
   - voice_victory.ogg   (Victory: "Well done.")
   - voice_overload.ogg  (Overload: "Too much Light.")
3. Place them in this directory
4. Rebuild the JAR

Or use ffmpeg to generate test tones:
   ffmpeg -f lavfi -i "sine=frequency=330:duration=2:sample_rate=44100" -af "volume=0.3" -c:a libvorbis voice_curious.ogg
