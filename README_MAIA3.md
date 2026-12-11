# Maia3 Integration - Complete Overview

## 📋 File Index & Navigation

### 📚 Documentation (Read First)
1. **INTEGRATION_SUMMARY.md** ← **START HERE**
   - Overview lengkap dari semua komponen
   - File structure dan checklist
   - Quick reference guide

2. **MAIA3_QUICK_START.md**
   - Quick implementation checklist
   - Compilation steps yang diringkas
   - Testing procedures

3. **SETUP_GUIDE.md**
   - Detailed step-by-step setup
   - Environment configuration
   - Troubleshooting guide
   - Performance optimization

4. **MAIA3_INTEGRATION.md**
   - Architecture deep-dive
   - Full flow explanation
   - Comparison dengan engines lain
   - References dan links

### 💾 Source Code - Java Classes

#### Engine Implementation
- **`engine/ChessyMaia.java`**
  - UCI wrapper untuk Maia3
  - Proses management
  - Thread-safe operations
  - **Methods**: `start()`, `analyze()`, `stop()`

- **`engine/ChessyEngineManager.java`**
  - Central engine selection
  - Multi-engine support
  - Auto-detection logic
  - **Methods**: `analyze()`, `isEngineAvailable()`, `getMaiaModelPath()`

- **`engine/ChessyEngineTest.java`**
  - Testing utilities
  - Diagnostics dan benchmarking
  - Performance comparison
  - **Methods**: `runDiagnostics()`, `compareEnginePerformance()`

#### Settings & UI
- **`ChessySettings.java`** (Updated)
  - Engine type constants
  - Settings persistence
  - **New Constants**: `ENGINE_AUTO`, `ENGINE_STOCKFISH`, `ENGINE_MAIA3`

- **`ui/EngineSettingsActivity.java`**
  - Full settings UI
  - Engine selection
  - Configuration controls
  - Diagnostics buttons

### 📱 Resources

#### Layout
- **`res/layout/settings_engine.xml`**
  - Complete settings UI layout
  - Engine spinner, sliders, buttons
  - Info displays

#### Values
- **`res/values/engines.xml`**
  - Engine type constants
  - Default settings
  - ELO ratings

- **`res/values/strings_engine.xml`**
  - Localized strings
  - Descriptions
  - Error messages

### 🔧 Native Code

#### C++ Implementation
- **`cpp/maia3_bridge.cpp`**
  - ONNX Runtime wrapper
  - UCI protocol implementation
  - Model loading & inference

- **`cpp/CMakeLists.txt`**
  - Build configuration
  - Dependency management

- **`cpp/build.sh`**
  - Automated build script
  - NDK auto-detection
  - ONNX Runtime auto-detection

---

## 🎯 Implementation Path

### Step 1: Understand Architecture (10 mins)
```
Read: INTEGRATION_SUMMARY.md
Then: MAIA3_INTEGRATION.md (architecture section)
```

### Step 2: Setup Environment (20 mins)
```
Read: SETUP_GUIDE.md → "Step 1: Setup Environment"
Commands:
  pkg install clang cmake onnxruntime-dev
  export NDK_PATH=...
```

### Step 3: Compile Native Bridge (30 mins)
```
Read: SETUP_GUIDE.md → "Step 2: Compile Native Bridge"
Or: MAIA3_QUICK_START.md → "Compilation Steps"

Execute:
  cd cpp
  chmod +x build.sh
  ./build.sh
```

### Step 4: Integrate Java Code (20 mins)
```
1. Copy engine files:
   - ChessyMaia.java ✓
   - ChessyEngineManager.java ✓
   - ChessyEngineTest.java ✓

2. Update ChessyLive.java:
   Old: ChessyEngine.analyze(paths, fen, depth, lines)
   New: ChessyEngineManager.analyze(context, paths, fen, depth, lines)

3. Add UI components:
   - EngineSettingsActivity.java
   - settings_engine.xml
```

### Step 5: Test & Verify (15 mins)
```
Run:
  ChessyEngineTest.runDiagnostics(context, paths)
  ChessyEngineTest.compareEnginePerformance(context, paths)
```

---

## 📂 File Locations

```
Project Root/
├── INTEGRATION_SUMMARY.md          ← Overview
├── MAIA3_QUICK_START.md           ← Quick start
├── SETUP_GUIDE.md                 ← Detailed guide
├── MAIA3_INTEGRATION.md           ← Architecture
├── maia3-5m.onnx                  ← Model file (exists)
│
├── chessEngine/src/main/
│   ├── java/dev/xzyyysh/chessengine/
│   │   ├── engine/
│   │   │   ├── ChessyMaia.java              ✓ NEW
│   │   │   ├── ChessyEngineManager.java     ✓ NEW
│   │   │   ├── ChessyEngineTest.java        ✓ NEW
│   │   │   ├── ChessyEngine.java            (existing)
│   │   │   └── ChessyUci.java               (existing)
│   │   │
│   │   ├── ui/
│   │   │   └── EngineSettingsActivity.java  ✓ NEW
│   │   │
│   │   └── ChessySettings.java              ✓ UPDATED
│   │
│   ├── cpp/
│   │   ├── maia3_bridge.cpp                 ✓ NEW
│   │   ├── CMakeLists.txt                   ✓ NEW
│   │   ├── build.sh                         ✓ NEW
│   │   └── build/libmaia3.so                (output)
│   │
│   └── res/
│       ├── layout/settings_engine.xml       ✓ NEW
│       └── values/
│           ├── engines.xml                  ✓ NEW
│           └── strings_engine.xml           ✓ NEW
│
└── libs/arm64-v8a/
    └── libmaia3.so                          (copy from build/)
```

---

## 🔑 Key Concepts

### Engine Types
```java
ENGINE_AUTO (0)       → Auto-select best available
ENGINE_STOCKFISH (1)  → Traditional eval engine
ENGINE_MAIA3 (2)      → Neural network engine
```

### How It Works
```
Java Code
    ↓
ChessyEngineManager (selects engine)
    ↓
ChessyMaia/ChessyUci (UCI wrapper)
    ↓
libmaia3.so / libstockfish.so (binary)
    ↓
ONNX Runtime / Stockfish
```

### Analysis Flow
```
1. User requests analysis
2. ChessyEngineManager.analyze() called
3. Engine type checked from settings
4. Appropriate wrapper loaded (Maia/Stockfish)
5. Position sent to engine
6. Engine processes (via ONNX for Maia3)
7. Best move + evaluation returned
```

---

## ✅ Verification Checklist

### After Compilation
- [ ] `file cpp/build/libmaia3.so` shows ELF 64-bit
- [ ] Size is ~200-300 KB
- [ ] Can execute: `./cpp/build/libmaia3.so --model maia3-5m.onnx`

### After Integration
- [ ] All Java files are in correct locations
- [ ] ChessyLive.java updated to use ChessyEngineManager
- [ ] Resource files added to res/ folder
- [ ] No compilation errors

### After Testing
- [ ] `ChessyEngineTest.runDiagnostics()` completes
- [ ] All 3 engines detected
- [ ] Engine switching works
- [ ] Analysis returns valid results

---

## 🚀 Usage Examples

### In Code
```java
// Simple analysis
ChessyEngine.Analysis result = ChessyEngineManager.analyze(
    context, paths, fen, 20, 1
);

// Get current engine
String engineName = ChessySettings.active().engineName();

// Switch engine
ChessySettings.active().setEngineType(ChessySettings.ENGINE_MAIA3);
ChessyEngineManager.stopAll();

// Run diagnostics
ChessyEngineTest.runDiagnostics(context, paths);
```

### In UI
```
Settings Activity
  ↓
Engine Spinner (Auto/Stockfish/Maia3)
  ↓
Info Display (Shows selected engine info)
  ↓
Diagnostics Button (Run tests)
  ↓
Test Button (Analyze test position)
```

---

## 📊 Comparison

| Aspect | Native | Stockfish | Maia3 |
|--------|--------|-----------|-------|
| Speed | ⚡⚡⚡ Fast | ⚡⚡ Medium | ⚡ Slow |
| Strength | 3800+ Elo | 3600+ Elo | 2600 Elo |
| Memory | Low | Low | Medium |
| Type | JNI | UCI Binary | UCI Binary |
| Best For | Strong analysis | Powerful play | Humanlike play |

---

## 🐛 Common Issues

| Issue | Cause | Solution |
|-------|-------|----------|
| Binary not found | Not compiled | Run `build.sh` |
| ONNX error | Library missing | `pkg install onnxruntime-dev` |
| Model not found | Wrong path | Check `getMaiaModelPath()` |
| Slow inference | CPU only | Normal - reduce depth |
| Handshake failed | Process issue | Check logs with adb logcat |

---

## 📞 Quick Reference

### Commands
```bash
# Build
cd cpp && chmod +x build.sh && ./build.sh

# Test
./cpp/build/libmaia3.so --model maia3-5m.onnx << 'EOF'
uci
isready
quit
EOF

# Copy
cp cpp/build/libmaia3.so libs/arm64-v8a/

# Check
file cpp/build/libmaia3.so
ls -lh maia3-5m.onnx
adb logcat | grep Chessy
```

### Java Methods
```java
// Core
ChessyEngineManager.analyze(context, paths, fen, depth, lines)
ChessySettings.active().engineType()
ChessyEngineTest.runDiagnostics(context, paths)

// Maia3 Specific
ChessyMaia.start(context, modelFile)
ChessyMaia.analyze(context, modelFile, fen, depth)
ChessyMaia.stop()

// Manager
ChessyEngineManager.getMaiaModelPath(context)
ChessyEngineManager.isEngineAvailable(context, paths, type)
ChessyEngineManager.getEngineInfo(context, paths, type)
```

---

## 📚 Documentation Map

```
INTEGRATION_SUMMARY.md
    ├─ Overview of all components
    ├─ File structure
    ├─ Checklist
    └─ Quick reference

MAIA3_QUICK_START.md
    ├─ File checklist
    ├─ Compilation steps
    ├─ Integration checklist
    └─ Testing procedures

SETUP_GUIDE.md
    ├─ Environment setup
    ├─ Detailed compilation
    ├─ Java integration
    ├─ Testing
    └─ Troubleshooting

MAIA3_INTEGRATION.md
    ├─ Architecture overview
    ├─ How engines work
    ├─ Compilation details
    ├─ Integration guide
    ├─ Comparison table
    ├─ Testing
    └─ References
```

---

## 🎁 What You Have

✅ **5 Java Classes**
- ChessyMaia (UCI wrapper)
- ChessyEngineManager (selection logic)
- ChessyEngineTest (testing)
- ChessySettings (config)
- EngineSettingsActivity (UI)

✅ **Native Code**
- maia3_bridge.cpp (ONNX wrapper)
- CMakeLists.txt (build config)
- build.sh (auto build script)

✅ **Resources**
- 1 Layout file
- 2 Resource files (strings & values)

✅ **Documentation**
- 4 Markdown files
- 1 This index file

---

## 🎯 Next Steps

1. **Read** INTEGRATION_SUMMARY.md (5 mins)
2. **Read** SETUP_GUIDE.md Step 1 (5 mins)
3. **Install** build tools (5 mins)
4. **Compile** native bridge (30 mins)
5. **Integrate** Java code (20 mins)
6. **Test** with diagnostics (10 mins)

**Total Time: ~75 minutes**

---

## 📞 Need Help?

1. Check SETUP_GUIDE.md → Troubleshooting section
2. Run diagnostics: `ChessyEngineTest.runDiagnostics()`
3. Check logs: `adb logcat | grep Chessy`
4. Verify files exist and are executable
5. Check ONNX Runtime installation

---

**Last Updated**: 2026-12-11T12:44:48Z
**Status**: ✅ Complete & Ready for Implementation
**Total Files**: 15 (11 created + 4 documentation)
**Integration Type**: JNI + Native ONNX Bridge
**Target**: Android (Termux) with Maia3 ONNX Model

