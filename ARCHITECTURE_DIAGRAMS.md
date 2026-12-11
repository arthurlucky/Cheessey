# Maia3 Integration - Architecture & Flow Diagrams

## 🏗️ System Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    ChessyLive.java                          │
│            (Main Analysis Loop / Game Interface)            │
└────────────────────────┬────────────────────────────────────┘
                         │
                         │ calls
                         ▼
         ┌───────────────────────────────┐
         │  ChessyEngineManager.java     │
         │  (Engine Selection Logic)     │
         │                               │
         │  - engine type selection      │
         │  - availability checking      │
         │  - fallback mechanism         │
         │  - model path resolution      │
         └───┬──────────────┬────────────┬────────────────┐
             │              │            │                │
      ENGINE_AUTO    ENGINE_STOCKFISH  ENGINE_MAIA3    (settings)
             │              │            │                │
             ▼              ▼            ▼                ▼
        ┌────────┐    ┌──────────┐  ┌─────────┐   ┌─────────────┐
        │ NATIVE │    │ChessyUci │  │ChessyMaia    ChessySettings
        │Engine  │    │(Stockfish)   │(Maia3) │   │.engineType()
        │(JNI)   │    │          │  │        │   └─────────────┘
        │libcee  │    │UCI Proto │  │UCI Proto
        │.so     │    │via stdio │  │via stdio
        └───┬────┘    └────┬─────┘  └────┬────┘
            │              │             │
            │              ▼             ▼
            │         ┌──────────────┐ ┌──────────────┐
            │         │libstockfish  │ │libmaia3.so   │
            │         │.so           │ │(C++ bridge)  │
            │         │(Binary)      │ │              │
            │         └──────┬───────┘ └────┬─────────┘
            │                │              │
            ▼                ▼              ▼
        ┌────────────────────────────────────────────┐
        │          Analysis Results                  │
        │  { move, cp, depth, pv, lines }           │
        └─────────────────────┬──────────────────────┘
                              │
                              ▼
                    ┌─────────────────┐
                    │  ChessyLive     │
                    │  Display Result │
                    └─────────────────┘
```

---

## 🔄 Engine Selection Flow

```
┌─────────────────────┐
│ ChessyEngineManager │
│    .analyze()       │
└──────────┬──────────┘
           │
           ▼
    ┌─────────────┐
    │ Check Type  │
    └──┬──┬──┬────┘
       │  │  │
 ┌─────┘  │  └────────┐
 │        │           │
 ▼        ▼           ▼
AUTO   STOCKFISH    MAIA3
 │        │           │
 │        │           │
 ▼        ▼           ▼
 
[AUTO Mode Priority]
     ↓
  Native (if paths != null)
     ↓ (if not available)
  Stockfish (if available)
     ↓ (if not available)
  Maia3 (if model found)
     ↓ (if none available)
  Error: "no engine available"
```

---

## 📊 Maia3 Engine Pipeline

```
┌─────────────────────────────────────────────────────────────┐
│                   ChessyMaia.java                           │
│                 (UCI Wrapper for Maia3)                     │
└──────────────────────────┬──────────────────────────────────┘
                           │
                    ┌──────▼─────────┐
                    │ 1. Start Mode  │
                    └──────┬─────────┘
                           │
                    ┌──────▼──────────────┐
                    │ ProcessBuilder()    │
                    │ Start libmaia3.so   │
                    │ with model param    │
                    └──────┬──────────────┘
                           │
                    ┌──────▼─────────────┐
                    │ 2. Handshake       │
                    │ send: "uci"        │
                    │ recv: "uciok"      │
                    └──────┬─────────────┘
                           │
                    ┌──────▼──────────────┐
                    │ 3. Set Position    │
                    │ send: "position    │
                    │        fen ..."    │
                    └──────┬──────────────┘
                           │
                    ┌──────▼──────────────┐
                    │ 4. Start Search    │
                    │ send: "go depth N" │
                    └──────┬──────────────┘
                           │
                    ┌──────▼───────────────┐
                    │ 5. Parse Output     │
                    │ recv: "info depth"  │
                    │        "bestmove"   │
                    └──────┬───────────────┘
                           │
                    ┌──────▼─────────────┐
                    │ 6. Return Result   │
                    │ ChessyEngine       │
                    │ .Analysis          │
                    └──────┬─────────────┘
                           │
                           ▼
                  ┌──────────────────┐
                  │ { move, cp,      │
                  │   depth, pv }    │
                  └──────────────────┘
```

---

## 🔌 Native Bridge Architecture

```
Java Layer
┌────────────────────────────────────┐
│  ChessyMaia.java                   │
│  ProcessBuilder + stdin/stdout     │
│  Thread-safe queue handling        │
└─────────┬────────────────────────────┘
          │ IPC (stdin/stdout)
          │
C++ Layer
┌─────────▼────────────────────────────┐
│  libmaia3.so (maia3_bridge.cpp)      │
│                                      │
│  ┌────────────────────────────┐      │
│  │ UCI Protocol Handler       │      │
│  │  - uci                     │      │
│  │  - isready                 │      │
│  │  - position fen            │      │
│  │  - go depth N              │      │
│  │  - quit                    │      │
│  └──────────┬─────────────────┘      │
│             │                        │
│  ┌──────────▼──────────────────┐    │
│  │ ONNX Runtime C++ API        │    │
│  │                             │    │
│  │  - Load session             │    │
│  │  - Create input tensor      │    │
│  │  - Run inference            │    │
│  │  - Get output logits        │    │
│  └──────────┬──────────────────┘    │
│             │                        │
│  ┌──────────▼──────────────────┐    │
│  │ Model Processing            │    │
│  │                             │    │
│  │  - Tokenize board           │    │
│  │  - Mask legal moves         │    │
│  │  - Softmax probabilities    │    │
│  │  - Select best move         │    │
│  └─────────────────────────────┘    │
└─────────┬────────────────────────────┘
          │ stdout (UCI output)
          │
Model Layer
┌─────────▼────────────────────────────┐
│  maia3-5m.onnx                       │
│  (Neural Network Model)              │
│                                      │
│  Input:  board tokens (1, 64, 97)   │
│  Output: move logits (4352)          │
└──────────────────────────────────────┘
```

---

## 📈 Data Flow: Position Analysis

```
START: User clicks "Analyze"
│
├─ FEN: "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
├─ Depth: 15
├─ Engine: ChessySettings.active().engineType() = 2 (MAIA3)
│
▼
ChessyEngineManager.analyze()
│
├─ Check: isEngineAvailable(MAIA3) ✓
├─ Call: ChessyMaia.analyze(context, model, fen, 15)
│
▼
ChessyMaia.analyze()
│
├─ Synchronized block
├─ Call: start(context, modelFile)
│   ├─ ProcessBuilder("libmaia3.so", "--model", "maia3-5m.onnx")
│   ├─ Create stdin/stdout readers
│   ├─ Send: "uci"
│   ├─ Recv: "id name Maia 3\nuciok"
│   ├─ Send: "isready"
│   └─ Recv: "readyok"
│
├─ Send: "position fen rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
├─ Send: "go depth 15"
│
├─ Wait for response (loop for 30 seconds):
│   ├─ Recv: "info depth 1 score cp 25 pv e2e4"
│   ├─ Parse: depth=1, cp=25, pv="e2e4"
│   ├─ Recv: "info depth 2 score cp 20 pv d2d4 d7d5"
│   ├─ Parse: depth=2, cp=20, pv="d2d4 d7d5"
│   │  ...
│   ├─ Recv: "bestmove e2e4 ponder e7e5"
│   ├─ Parse: bestmove="e2e4"
│   └─ Break loop
│
▼
Build Analysis object
│
├─ move: "e2e4"
├─ cp: 25
├─ depth: 15
├─ pv: "e2e4 e7e5 g1f3 ..."
├─ lines: [all pv lines]
└─ ok: true

▼
Return to ChessyLive.java

▼
Display on board
├─ Highlight best move
├─ Show evaluation
├─ Display variations
└─ Update UI

END
```

---

## 🎮 Engine Selection Diagram

```
                        User Settings
                              │
                              ▼
                    ┌─────────────────────┐
                    │ EngineSettingsUI    │
                    │                     │
                    │ [Auto ▼]           │
                    │ [Stockfish ▼]      │
                    │ [Maia3 ▼]          │
                    └──────────┬──────────┘
                               │
                        select engine
                               │
                               ▼
                    ┌──────────────────────┐
                    │ ChessySettings       │
                    │ .setEngineType(id)   │
                    │                      │
                    │ SharedPreferences    │
                    │ key="engine_type"    │
                    │ value=0|1|2          │
                    └──────────┬───────────┘
                               │
                     when analyze() called
                               │
                               ▼
                    ┌──────────────────────┐
                    │ ChessyEngineManager  │
                    │ .analyze()           │
                    └──────────┬───────────┘
                               │
                        get engineType from settings
                               │
                ┌──────────────┼──────────────┐
                │              │              │
                ▼              ▼              ▼
            (0: AUTO)    (1: STOCKFISH)   (2: MAIA3)
                │              │              │
                │              │              │
         ┌──────┴─────┐     │              │
         │            │     │              │
      Native?  Stockfish?  Maia3?    ChessyMaia.analyze()
         │        │        │
         ├─→[✓]   └─→[✓]   └─→[✓]
         │
         └─→[✗] → Stockfish?
                    │
                    ├─→[✓]
                    │
                    └─→[✗] → Maia3?
                            │
                            ├─→[✓]
                            │
                            └─→[✗] → ERROR
```

---

## 🧪 Testing Flow

```
ChessyEngineTest.runDiagnostics()
│
├─ testNativeEngine()
│  ├─ ChessyEngine.ensure(paths) ✓/✗
│  ├─ ChessyEngine.analyze() 
│  └─ Log results
│
├─ testStockfishEngine()
│  ├─ ChessyUci.available() ✓/✗
│  ├─ ChessyUci.start()
│  ├─ ChessyUci.analyze()
│  ├─ ChessyUci.stop()
│  └─ Log results
│
├─ testMaia3Engine()
│  ├─ getMaiaModelPath() ✓/✗
│  ├─ ChessyMaia.available() ✓/✗
│  ├─ ChessyMaia.start()
│  ├─ ChessyMaia.analyze()
│  ├─ ChessyMaia.stop()
│  └─ Log results
│
└─ compareEnginePerformance()
   ├─ Time Native engine (10-50ms)
   ├─ Time Stockfish (100-500ms)
   ├─ Time Maia3 (200-1000ms)
   └─ Output: Performance table
```

---

## 🔧 Build Process

```
SOURCE
   │
   ├─ maia3_bridge.cpp
   │  └─ ONNX Runtime C++ API calls
   │     └─ CMakeLists.txt configuration
   │
   └─ build.sh
      ├─ Detect NDK path
      ├─ Detect ONNX Runtime
      │
      ├─ cmake -DANDROID_ABI=arm64-v8a ...
      │
      ├─ cmake --build . --config Release
      │
      └─ Output: libmaia3.so

BINARY
   │
   └─ libmaia3.so (200-300 KB)
      ├─ Copy to libs/arm64-v8a/
      │
      └─ Included in APK
         └─ Loaded at runtime by Java via
            ProcessBuilder("/data/app/.../lib/libmaia3.so")
```

---

## 📦 APK Structure (After Integration)

```
app-release.apk
│
├─ lib/
│  └─ arm64-v8a/
│     ├─ libcee.so            (Native engine - existing)
│     ├─ libstockfish.so       (Stockfish - if included)
│     └─ libmaia3.so           ✓ NEW
│
├─ assets/
│  └─ maia3-5m.onnx           ✓ NEW (or in app data dir)
│
├─ res/
│  ├─ layout/
│  │  └─ settings_engine.xml   ✓ NEW
│  │
│  └─ values/
│     ├─ engines.xml           ✓ NEW
│     └─ strings_engine.xml    ✓ NEW
│
└─ classes.dex
   └─ ChessyMaia.class         ✓ NEW
   └─ ChessyEngineManager.class ✓ NEW
   └─ EngineSettingsActivity.class ✓ NEW
```

---

## 🔄 Thread Safety

```
Main Thread (UI)
    │
    ├─ ChessyLive.analyzePosition()
    │  └─ Call: ChessyEngineManager.analyze()
    │
    └─ EngineSettingsActivity.testEngine()
       └─ Call in background thread:
          Thread(() → ChessyEngineManager.analyze())
          └─ Handler.post(updateUI)

Analysis Thread (Backend)
    │
    ├─ Synchronization Point
    │  ├─ synchronized(LOCK) { }
    │  │  ├─ Check if process running
    │  │  ├─ Start if needed
    │  │  ├─ Send position
    │  │  ├─ Send go command
    │  │  └─ Parse output
    │  │
    │  └─ Process stdin/stdout thread
    │     ├─ Daemon thread
    │     ├─ Read output lines
    │     └─ Offer to queue
    │
    └─ No race conditions
       └─ LOCK protects all state
```

---

## ✅ State Machine: Engine Lifecycle

```
           START
             │
             ▼
        [STOPPED]
             │
       .start() called
             │
             ▼
     ┌──[STARTING]──┐
     │              │
     │  Process OK? │
     │              │
     ├─Yes→ Handshake
     │        │
     │        ├─ send "uci"
     │        ├─ recv "uciok" ✓
     │        │
     │        └─→ [READY]
     │             │
     │        .analyze() called
     │             │
     │             ├─ send "position fen ..."
     │             ├─ send "go depth N"
     │             ├─ recv "info ..."
     │             ├─ recv "bestmove ..."
     │             │
     │             └─→ [ANALYZING] → [READY]
     │
     └─No→ [ERROR]
              │
        .stop() called
              │
              ▼
         [STOPPED]
```

---

## 📡 UCI Protocol Communication

```
Client (Java)              Server (libmaia3.so)
    │                             │
    ├─ "uci" ─────────────────────>
    │                             │
    <────── "id name Maia 3" ──────┤
    <────── "id author Facebook" ──┤
    <────── "uciok" ───────────────┤
    │
    ├─ "isready" ───────────────────>
    │                             │
    <────── "readyok" ──────────────┤
    │
    ├─ "position fen ..." ───────────>
    │                             │
    ├─ "go depth 15" ──────────────>
    │                             │
    <────── "info depth 1 score..." ┤
    <────── "info depth 2 score..." ┤
    │                             │
    <────── "bestmove e2e4 ..." ────┤
    │
    ├─ "quit" ──────────────────────>
    │                             │
    <────── (process exit) ─────────┤
```

---

## 🎯 Summary

**Total Components**: 15 files
- **5 Java classes** (engine logic + UI)
- **1 C++ source** (ONNX bridge)
- **2 Build configs** (CMake + shell script)
- **3 Resource files** (layout + strings)
- **4 Documentation** (guides + reference)

**Key Features**:
- ✅ Multi-engine support (3 engines)
- ✅ Automatic engine selection
- ✅ Thread-safe operations
- ✅ Full diagnostics
- ✅ Performance testing
- ✅ Complete UI

**Status**: 🟢 Ready for Implementation

