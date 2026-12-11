# Setup Maia3 Engine - Panduan Praktis

## 🎯 Target Anda

Anda sudah punya file `maia3-5m.onnx` dan ingin menggunakannya sebagai engine untuk aplikasi chess.

---

## ✅ Checklist

Untuk Maia3 bisa jalan, Anda butuh:

- [x] File model ONNX (`maia3-5m.onnx`) - **SUDAH ADA**
- [ ] Binary wrapper (`libmaia3.so`) - **PERLU CEK**
- [ ] File di lokasi yang benar - **PERLU CONFIG**
- [ ] Engine setting di-set ke Maia3 - **PERLU SETUP**

---

## 🔍 Step 1: Verifikasi Binary Maia3

### Cek apakah `libmaia3.so` sudah ada:

```bash
# Cek di project structure
find /data/data/com.termux/files/home/Cheesey/repo -name "libmaia3.so" -type f

# Cek di APK (jika sudah build)
unzip -l app-release.apk | grep libmaia3

# Cek di native lib directory
ls -la /data/data/com.termux/files/home/Cheesey/app-release/lib/arm64-v8a/libmaia3.so 2>/dev/null || echo "Not found"
```

### Jika `libmaia3.so` TIDAK ada:

**Opsi A: Compile dari source (jika ada C++ code)**
```bash
# Navigate ke folder dengan CMakeLists.txt
cd /data/data/com.termux/files/home/Cheesey/repo/[cpp-folder]

# Build
cmake . && make

# Output akan di: build/libmaia3.so
```

**Opsi B: Download prebuilt binary**
- Cari di repository Maia3: https://github.com/CSSLab/maia
- Download untuk ARM64 architecture

**Opsi C: Gunakan Stockfish sebagai fallback**
- Jika tidak bisa compile Maia3, sistem akan auto-fallback ke Stockfish

---

## 📂 Step 2: Lokasi Model File

File model harus di **salah satu** dari lokasi ini:

### Lokasi Prioritas (cek urut):

```
1. Cache Directory:
   ~/.cache/maia3-5m.onnx
   atau
   ~/.cache/models/maia3-5m.onnx

2. Files Directory (Development):
   ~/.local/share/files/maia3-5m.onnx
   atau
   ~/.local/share/files/data/maia3-5m.onnx

3. External Files Directory:
   ~/.local/share/maia3-5m.onnx
```

### Quick Setup - Copy model ke cache:

```bash
# Buat directory jika belum ada
mkdir -p ~/.cache

# Copy file model Anda
cp /data/data/com.termux/files/home/Cheesey/repo/chessEngine/src/main/java/dev/xzyyysh/chessengine/maia3-5m.onnx ~/.cache/

# Verifikasi
ls -lh ~/.cache/maia3-5m.onnx
```

---

## ⚙️ Step 3: Configure Engine Selection

### Option A: Programmatic (dalam Java code)

**File:** Cari di mana `ChessyEngineManager.analyze()` dipanggil:

```java
import dev.xzyyysh.chessengine.ChessySettings;

// Setup engine
ChessySettings settings = ChessySettings.active();
settings.setEngineType(ChessySettings.ENGINE_MAIA3);  // ← Use Maia3

// Atau
settings.setEngineType(ChessySettings.ENGINE_AUTO);   // ← Auto-detect (Maia3 jika available)
```

### Option B: Dari Settings UI

Jika ada settings activity/fragment, tambahkan radio button/dropdown:

```java
// In SettingsActivity or SettingsFragment
Spinner engineSpinner = findViewById(R.id.engine_spinner);
engineSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
    @Override
    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
        int engineType = getEngineTypeFromPosition(position);
        ChessySettings.active().setEngineType(engineType);
    }
    
    @Override
    public void onNothingSelected(AdapterView<?> parent) {}
});

private int getEngineTypeFromPosition(int position) {
    switch (position) {
        case 0: return ChessySettings.ENGINE_AUTO;
        case 1: return ChessySettings.ENGINE_STOCKFISH;
        case 2: return ChessySettings.ENGINE_MAIA3;
        default: return ChessySettings.ENGINE_AUTO;
    }
}
```

---

## 🧪 Step 4: Test Maia3

### Via ADB/Termux:

```java
// Create simple test script
// File: TestMaia3.java

import android.content.Context;
import dev.xzyyysh.chessengine.engine.ChessyEngineManager;
import dev.xzyyysh.chessengine.engine.ChessyEngine;
import dev.xzyyysh.chessengine.ChessySettings;

public class TestMaia3 {
    
    public static void test(Context context) {
        // Set engine ke Maia3
        ChessySettings.active().setEngineType(ChessySettings.ENGINE_MAIA3);
        
        // Test analysis
        String fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";  // Starting position
        
        ChessyEngine.Analysis result = ChessyEngineManager.analyze(
            context, 
            null,  // paths
            fen, 
            10,    // depth
            1      // lines
        );
        
        if (result.failed) {
            System.err.println("FAILED: " + result.error);
        } else {
            System.out.println("SUCCESS!");
            System.out.println("Best move: " + result.move);
            System.out.println("Evaluation: " + result.cp + " centipawns");
            System.out.println("PV: " + result.pv);
        }
    }
}
```

### Check logs:

```bash
# Real-time logs
adb logcat | grep -E "chessy|maia|uci"

# Atau lewat Termux
logcat | grep -E "maia|chessy"
```

**Expected output jika berhasil:**
```
I/CheesseyInit: maia started /data/data/com.termux/.../libmaia3.so model=/cache/maia3-5m.onnx
I/CheesseyInit: found maia model in cache: /cache/maia3-5m.onnx
I/CheesseyInit: maia ready
I/CheesseyInit: maia best=e2e4 cp=50 pv=e2e4 g8f6
```

**Jika error:**
```
E/CheesseyInit: maia binary not found      → libmaia3.so tidak ada
E/CheesseyInit: maia3 model not found      → Model file tidak di-detect
E/CheesseyInit: maia handshake failed      → Binary crash/not compatible
```

---

## 🔧 Step 5: Troubleshooting

### Problem 1: "maia3 model not found"

**Solution:**
```bash
# Verifikasi file ada
ls -lh /data/data/com.termux/files/home/Cheesey/repo/chessEngine/src/main/java/dev/xzyyysh/chessengine/maia3-5m.onnx

# Copy ke cache directory
mkdir -p ~/.cache
cp maia3-5m.onnx ~/.cache/

# Atau ke app files
mkdir -p ~/.local/share/files
cp maia3-5m.onnx ~/.local/share/files/
```

### Problem 2: "maia binary not found"

**Solution:**
```bash
# Cek apakah libmaia3.so ada
find /data/data/com.termux/files/home/Cheesey -name "libmaia3.so" -type f

# Jika tidak ada:
# 1. Compile dari source C++
# 2. Atau download prebuilt
# 3. Atau tambahkan ke Android.mk/CMakeLists.txt

# Pastikan di APK struktur:
# lib/arm64-v8a/libmaia3.so
# lib/armeabi-v7a/libmaia3.so (jika support 32-bit)
```

### Problem 3: "maia handshake failed"

**Solution:**
```bash
# Binary mungkin crash atau incompatible
# Check:
1. Architecture match (ARM64 vs ARMv7)?
2. Dependency missing (libc++_shared.so)?
3. Permission? File harus executable

# Fix permissions
chmod +x ~/.local/share/lib/libmaia3.so

# Check dependencies
adb shell nm -D ~/.local/share/lib/libmaia3.so | head -20
```

### Problem 4: Fallback ke Stockfish

Jika Maia3 tidak work, system akan otomatis gunakan:

```
Priority: Native Engine > Stockfish > Maia3
```

Ini NORMAL behavior. Stockfish sebagai backup sudah built-in.

---

## 📊 Expected Performance

Dengan Maia3 pada depth 10:

| Hardware | Move Time | Quality |
|----------|-----------|---------|
| Recent Phone | 1-3 sec | Good (Human-like) |
| Termux/Emulator | 5-15 sec | Slower tapi ok |

Perbandingan Stockfish vs Maia3:
- **Stockfish**: Lebih kuat tapi kurang "manusiawi"
- **Maia3**: Lebih manusiawi, cocok untuk learning

---

## ✨ Advanced: Customize Model Search Path

Jika ingin ubah lokasi search, edit `ChessyEngineManager.getMaiaModelPath()`:

```java
public static File getMaiaModelPath(Context context) {
    if (context == null) {
        return null;
    }

    // Tambahkan lokasi custom Anda
    String[] candidates = {
        "maia3-5m.onnx",
        "models/maia3-5m.onnx",
        "data/maia3-5m.onnx",
        // ADD: Custom location
        "maia/maia3-5m.onnx",
        "../maia3-5m.onnx"  // Parent directory
    };

    // ... rest of code
}
```

---

## 🎓 Referensi

- **Maia3 Repository**: https://github.com/CSSLab/maia
- **UCI Protocol**: http://wbec-ridderkerk.nl/html/UCIProtocol.html
- **ONNX Runtime**: https://onnxruntime.ai/

---

## 📋 Checklist Implementasi

```
[ ] Verifikasi libmaia3.so ada
[ ] Copy maia3-5m.onnx ke cache directory
[ ] Set ENGINE_MAIA3 di ChessySettings
[ ] Build & deploy app
[ ] Test dengan depth 5-10
[ ] Check logs untuk errors
[ ] Adjust depth/threads sesuai device
[ ] (Optional) Add UI untuk engine selection
```

---

**Sudah siap!** Jika ada error, check logs dan lihat bagian Troubleshooting.

