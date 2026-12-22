# Notes app — future ideas

Parked ideas, not committed work. Rough priority order within each section.

## 1. Insights & reports

### Weekly report (every Sunday evening, local notification + in-app card)
- Notes created / edited, tasks completed vs. added, current streak.
- Most-used folders, busiest day and time of day.
- Carry-over: unchecked tasks from this week, one tap to move them to next week.
- Reminders: how many fired, how many were completed on time.
- Shareable summary card (image) in the app's peach style.

### Monthly report (1st of the month)
- Month-over-month comparison: notes, words written, tasks done.
- Folder breakdown chart; pinned / locked / shared counts.
- Longest streak, best week, notes you never reopened ("forgotten notes").
- Cleanup suggestions: empty notes, duplicates, old trash, large images.

### Yearly wrap (December, "Your year in Notes")
- Story-style swipeable screens (like a year-in-review): total notes, words, tasks completed, top folders, busiest month, longest streak.
- Your "first note of the year" and "most-edited note".
- Writing time-of-day personality (night owl / early bird).
- Shareable cards per screen; export as PDF.

## 2. AI-based features (privacy first: on-device where possible, opt-in for cloud)
- **Smart suggestions:** suggest a folder, title and tags for a new note; suggest turning bullet text into a checklist.
- **Summaries:** one-tap summary of a long note; "catch me up" digest of the last week's notes.
- **Action extraction:** pull tasks and dates out of free text and offer to create reminders.
- **Semantic search:** search by meaning ("that idea about the trip budget"), not just keywords.
- **Related notes:** show linked / similar notes at the bottom of a note.
- **Rewrite helpers:** fix grammar, shorten, change tone; voice note -> clean text transcription.
- **Proactive nudges:** "You have 3 unfinished tasks from Monday", "This note has a date tomorrow".
- Open question: on-device models (Apple Foundation Models / Gemini Nano) vs. a server call; must be opt-in and never upload locked notes.

## 3. Capture & organising
- Home screen widgets (quick note, pinned note, tasks) for Android and iOS.
- Share-extension / "Share to Notes" from other apps; quick-capture from lock screen / Control Center.
- Tags in addition to folders; nested folders; saved searches / smart folders.
- Note templates (daily journal, meeting, shopping list, trip plan).
- Recurring reminders and location-based reminders.
- Voice notes, document scan (OCR), and link previews.
- Daily journaling prompt and mood tracking feeding the reports above.

## 4. Sync, sharing & collaboration
- Image sync through object storage (R2 / S3 + Worker) instead of base64 in Realtime Database.
- Real conflict resolution (per-note merge, version history, restore previous version).
- Share a note by link (read-only) or invite someone to edit a shared note / folder.
- End-to-end encrypted locked notes; biometric unlock.
- Web app / desktop companion.

## 5. Platform polish
- Full adaptive support for tablets / foldables (tabletop posture, drag and drop between windows, hardware-keyboard shortcuts).
- Apple Watch / Wear OS quick capture.
- Siri / Google Assistant shortcuts ("Add to my shopping list").
- Accessibility pass: dynamic type, TalkBack / VoiceOver audit, reduced motion.
- Localisation (Hindi first).

## 6. Product & growth
- Premium tier ideas: AI features, larger sync storage, yearly wrap extras.
- Referral / share-the-app card; in-app rating prompt after a positive moment.
- Public web page for account and data deletion (Play requirement) and privacy policy.
