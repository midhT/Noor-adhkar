# Quran word-by-word recitation sync

All recitation data now comes from Quran.com's public v4 API (Quran Foundation):

- Reciters: `GET /resources/chapter_reciters`
- Full-surah audio, verse timings and word segments: `GET /chapter_recitations/{reciter}/{surah}?segments=true`

Each timestamp has `verse_key`, `timestamp_from`, `timestamp_to` and `segments` (`[word, start_ms, end_ms]`).
The reader highlights the recited verse from those times and the current word from the segments. If a reciter has
no timings for a surah the reader says so instead of guessing.
