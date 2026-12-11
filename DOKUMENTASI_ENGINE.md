# Dokumentasi Engine Chess - Cara Kerja & Penggantian Engine

## 📋 Ringkasan Arsitektur

Sistem ini mendukung **3 engine** yang berbeda dengan fallback otomatis:

```
Priority: Native Engine > Stockfish > Maia3
```

---

## 🔧 Cara Kerja Stockfish

### 1. **Loading Stockfish**

Stockfish di-load dari **native binary** (file `.so`) yang di-extract dari APK:

**File:** `ChessyUci.java`

```java
// Line 24: Binary name
private static final String BINARY = "libstockfish.so";

// Line 316-349: Mencari binary di folder library
private static File binary(Context context) {
    File file = candidate(ownLibDir());           // Cari di folder app
    if (file == null) {
        file = candidate(context == null ? null : 
            context.getApplicationInfo().nativeLibraryDir);
    }
    if (file == null) {
        CheesseyInit.e("uci binary missing in " + ownLibDir());
    }
    return file;
}
```

**Lokasi library:** 
- Dicari di `nativeLibraryDir` dari `ApplicationInfo`
- Biasanya: `/data/data/com.termux/files/home/Cheesey/app-release/lib/arm64-v8a/`
- Di-extract dari APK oleh `ChessyLibraries.java` saat app start

### 2. **Inisialisasi Process**

Ketika `ChessyUci.start(context)` dipanggil:

```java
// Line 74-86
ProcessBuilder builder = new ProcessBuilder(binary.getAbsolutePath());
builder.redirectErrorStream(true);
process = builder.start();
input = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
```

### 3. **UCI Handshake**

Setelah process start, dilakukan UCI handshake:

```java
// Line 88-94
send("uci");
String line = await(HANDSHAKE_TIMEOUT_MS, "uciok");  // Tunggu response
if (line == null) {
    // Handshake failed
    stop();
    return false;
}
```

### 4. **Analysis Flow**

```
ChessyEngineManager.analyze()
  ↓
ChessyUci.analyze()
  ↓
1. Start process (jika belum jalan)
2. Send: "position fen <FEN>"
3. Send: "go depth <DEPTH>"
4. Parse output (info lines)
5. Tunggu "bestmove" response
  ↓
Return ChessyEngine.Analysis
```

---

## 🤖 Cara Kerja Maia3

### 1. **Model File Location**

File ONNX Anda (`maia3-5m.onnx`) sudah ada di:
```
/data/data/com.termux/files/home/Cheesey/repo/chessEngine/src/main/java/dev/xzyyysh/chessengine/maia3-5m.onnx
```

Sistem mencari model di berbagai lokasi (line 127-174 ChessyEngineManager):

```java
String[] candidates = {
    "maia3-5m.onnx",
    "models/maia3-5m.onnx",
    "data/maia3-5m.onnx"
};

// Cari di:
// 1. context.getCacheDir()
// 2. context.getFilesDir()
// 3. context.getExternalFilesDir()
```

### 2. **Loading Maia3**

Maia3 juga di-load dari **native binary**:

**File:** `ChessyMaia.java`

```java
// Line 28: Binary name
private static final String BINARY = "libmaia3.so";

// Line 79-82: Start dengan model file
ProcessBuilder builder = new ProcessBuilder(
    binary.getAbsolutePath(),
    "--model", maiaModel.getAbsolutePath()  // ← Model di-pass sebagai argument
);
```

### 3. **Analysis Flow (sama seperti Stockfish)**

```
ChessyEngineManager.analyze()
  ↓
ChessyMaia.analyze()
  ↓
1. Start process dengan model file
2. Send: "position fen <FEN>"
3. Send: "go depth <DEPTH>"
4. Parse output (info lines)
5. Tunggu "bestmove" response
```

---

## ⚙️ Engine Selection

### ChessySettings (Settings Engine)

**File:** `ChessySettings.java`

Engine dipilih via settings:

```java
public static final int ENGINE_AUTO = 0;
public static final int ENGINE_STOCKFISH = 1;
public static final int ENGINE_MAIA3 = 2;

int engineType = ChessySettings.active().engineType();
```

### Auto Mode (Default)

Jika pilih `ENGINE_AUTO`, sistem mencoba dengan priority:

```java
// ChessyEngineManager.analyzeAuto() - Line 60-89

if (paths != null && ChessyEngine.ensure(paths)) {
    // Try native engine (fastest)
    return ChessyEngine.analyze(paths, fen, depth, lines);
}

if (ChessyUci.available(context)) {
    // Try Stockfish
    return ChessyUci.analyze(context, fen, depth);
}

File maiaModel = getMaiaModelPath(context);
if (maiaModel != null && maiaModel.isFile()) {
    // Try Maia3
    return ChessyMaia.analyze(context, maiaModel, fen, depth);
}

return ChessyEngine.Analysis.failed("no engine available");
```

---

## 🔄 Cara Mengganti Engine atau Menambah Engine Baru

### Opsi 1: Gunakan Engine Maia3 (Sudah Ada Model)

Sudah ada file `maia3-5m.onnx` di folder. Untuk menggunakannya:

1. **Di Settings**, pilih `ENGINE_MAIA3`
2. System akan otomatis mencari file model
3. Pastikan file ada di salah satu lokasi yang dicek

### Opsi 2: Tambah Engine Baru

Untuk menambah engine baru (misalnya engine lain), ikuti pattern:

#### Step 1: Buat Class Baru (misalnya `ChessyAlphaZero.java`)

```java
package dev.xzyyysh.chessengine.engine;

public final class ChessyAlphaZero {
    private static final String BINARY = "libalphazero.so";  // ← Binary name
    
    public static boolean available(Context context, File modelFile) {
        return modelFile != null && modelFile.isFile() && binary(context) != null;
    }
    
    public static ChessyEngine.Analysis analyze(Context context, File modelFile, String fen, int depth) {
        // Same pattern as ChessyUci atau ChessyMaia
        // 1. Start process
        // 2. Send position & go commands
        // 3. Parse output
        // 4. Return analysis
    }
    
    public static void stop() {
        // Stop process
    }
    
    public static String name() {
        return "AlphaZero";
    }
    
    // Helper methods (private static File binary(), send(), await(), etc.)
}
```

#### Step 2: Add Engine Type ke `ChessySettings.java`

```java
public static final int ENGINE_ALPHAZERO = 3;  // ← New type
```

#### Step 3: Update `ChessyEngineManager.java`

```java
public static ChessyEngine.Analysis analyze(...) {
    switch (engineType) {
        case ChessySettings.ENGINE_STOCKFISH:
            return analyzeStockfish(context, fen, depth);
        case ChessySettings.ENGINE_MAIA3:
            return analyzeMaia3(context, fen, depth);
        case ChessySettings.ENGINE_ALPHAZERO:  // ← New case
            return analyzeAlphaZero(context, fen, depth);
        case ChessySettings.ENGINE_AUTO:
        default:
            return analyzeAuto(context, paths, fen, depth, lines);
    }
}

// Method baru
private static ChessyEngine.Analysis analyzeAlphaZero(
        Context context, String fen, int depth) {
    File modelFile = getAlphaZeroModelPath(context);
    if (modelFile == null || !modelFile.isFile()) {
        return ChessyEngine.Analysis.failed("alphazero model not found");
    }
    return ChessyAlphaZero.analyze(context, modelFile, fen, depth);
}

// Helper untuk cari model file
private static File getAlphaZeroModelPath(Context context) {
    // Same pattern sebagai getMaiaModelPath()
}
```

#### Step 4: Pastikan Binary Ada

Binary file (`.so`) harus:
1. Di-include dalam APK di folder `lib/<ABI>/`
2. Atau di-extract dari asset ke folder library saat runtime

---

## 📊 Perbandingan Engine

| Engine | Type | Binary | Model File | Speed | Accuracy |
|--------|------|--------|-----------|-------|----------|
| **Native** | Native C++ | - | - | ⚡⚡⚡ Fastest | ⭐⭐⭐⭐⭐ |
| **Stockfish** | UCI Protocol | `libstockfish.so` | - | ⚡⚡ Fast | ⭐⭐⭐⭐⭐ |
| **Maia3** | ONNX Model | `libmaia3.so` | `maia3-5m.onnx` | ⚡ Moderate | ⭐⭐⭐⭐ |

---

## 🚀 Langkah-Langkah untuk Menggunakan Maia3

Karena file `maia3-5m.onnx` sudah ada:

1. **Copy model ke lokasi yang benar:**
   ```bash
   # Ke app cache
   cp maia3-5m.onnx ~/.cache/com.termux/maia3-5m.onnx
   
   # Atau ke app files dir (development)
   cp maia3-5m.onnx ~/.local/share/com.termux/data/maia3-5m.onnx
   ```

2. **Di Java code, set engine ke Maia3:**
   ```java
   ChessySettings settings = ChessySettings.active();
   settings.setEngineType(ChessySettings.ENGINE_MAIA3);
   ```

3. **Atau gunakan AUTO mode** (akan auto-detect Maia3 jika available)

---

## 🔍 Debug Logs

Gunakan `CheesseyInit` untuk logging:

```
"stockfish not available"              → Stockfish binary tidak ditemukan
"maia3 model not found"                → Model file tidak ditemukan
"uci handshake failed"                 → Stockfish process tidak respond
"maia binary not found"                → libmaia3.so tidak ada
"found maia model in cache"            → Model ditemukan, lokasi mana
```

Check logs dengan:
```bash
logcat | grep "chessy\|uci\|maia"
```

---

## 📁 File Struktur Penting

```
chessEngine/
├── src/main/java/dev/xzyyysh/chessengine/
│   ├── engine/
│   │   ├── ChessyEngineManager.java    ← Main dispatcher
│   │   ├── ChessyUci.java               ← Stockfish wrapper
│   │   ├── ChessyMaia.java              ← Maia3 wrapper
│   │   ├── ChessyEngine.java            ← Native engine wrapper
│   │   └── ChessyCandidate.java         ← Result structure
│   ├── ChessySettings.java              ← Engine selection
│   ├── CheesseyInit.java                ← Logging
│   ├── CheesseyPaths.java               ← Path management
│   └── loader/
│       └── ChessyLibraries.java         ← Extract .so dari APK
│
└── libs/
    └── [engine binaries di-extract ke sini]
```

---

## 🎯 Kesimpulan

**Stockfish** di-load dari binary `.so` yang di-extract dari APK. Engine dapat diganti dengan:

1. **Langsung gunakan Maia3** (sudah ada model file)
2. **Tambah engine baru** dengan ikuti pattern yang sama (binary + wrapper class)
3. **Modify ChessyEngineManager** untuk mendaftarkan engine baru

Semua engine berkomunikasi via **UCI Protocol**, jadi mudah diganti!

