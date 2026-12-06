# CICTrouble: A Student Life RPG

CIT 240 Object-Oriented Programming final project. CICTrouble is a single-player Java Swing game about an ICT student balancing coursework and daily needs during five days of modular learning.

## Build and run

Install JDK 17. Open PowerShell in the extracted `CICTrouble` folder or the repository root, where `src/` and `assets/` sit beside this README.

```powershell
javac -encoding UTF-8 -d out src/*.java
java -cp out Main
```

Select **Play**, choose an academic program, and continue through the university announcement. Select **Start Day 1** to begin. **Settings** controls music volume and mute.

## Play

- Complete all **10 Java assignments** across four subjects by the end of Day 5. You start each day at 08:00 with 8 Action Points (AP).
- Click bedroom objects to open action previews. Use the desk for assignments, the bed to rest, and the fridge, phone, and door for other actions.
- Track assignments in the checklist and outcomes in the activity log. Choose **Latest** to jump to the most recent log entry.
- Finish Day 5 with all 10 assignments complete and all five stats at 50 or higher for **SIGNAL: CONNECTED**. Completing all 10 with a stat below 50 and Sanity above 0 gives **ANOTHER DAY**. Running out of Sanity or finishing Day 5 with fewer than 10 completed assignments gives **BURNED OUT**.

## Project files

| Folder | Contents |
| --- | --- |
| `src/` | Java source for the game engine, player state, tasks, Swing interface, coding exercises, and audio |
| `assets/` | Artwork, fonts, soundtracks, and font licenses. See the [asset inventory](assets/README.md). |
| `tests/` | Standalone Java tests for gameplay, AP, coding assignments, and academic programs |

## Run the tests

```powershell
javac -encoding UTF-8 -d out src/*.java tests/*.java
java -ea -cp out GameTest
java -ea -cp out ActionPointTest
java -ea -cp out CodeTaskTest
java -ea -cp out StudentProgramTest
```
