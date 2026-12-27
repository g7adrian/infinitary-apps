# Where a step happens, and what a phone attaches

The captain chose to name where a step works after two errors: a card named the computer whose window had answered as the place of a browser step that was on another computer, and the first mate sent the captain to attach a file type a phone cannot attach.

- In `FLEET_WORK` (`src/core/prompts/fleetWork.ts`), its one home: a phone attaches only photos to a message or a card reply, so any other file is asked from a computer's window with Add files. The first mate's fixed context grows by about 40 tokens.
- In the `app_change` answer for a hands action, its one home: the offered Settings button works only in a computer's window, and which computer is the first mate's.
- The crew's rule on where the captain is (`captainPlaceRule`, `src/core/pi/piResources.ts`) no longer calls the answering window the place where they are. A step in a browser or another app names a computer only when known, and otherwise the card asks. This is crew text only.

## Changed crewmate instructions

1. prompt
   - Before: Beside each of the captain's choices and replies, and in emit_card's answer, the app names the computer or phone whose window they used, which is where they are, whatever a card's words said.
   - After: Beside each of the captain's choices and replies, and in emit_card's answer, the app names the computer or phone whose window they used, whatever a card's words said.
   - Mark: dropped “which is where they are”, since the window identifies where the answer came from, not where the person is now.
2. prompt
   - Before: A card that needs the captain at one of these computers names that computer, the one they are using now, and how to reach it from there.
   - After: A card that needs the captain at one of these computers names that computer, the one whose window they used, and how to reach it from there.
   - Mark: dropped “the one they are using now”, since the last answer may have come from another computer.
