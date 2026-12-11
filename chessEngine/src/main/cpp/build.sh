#!/bin/bash

# Maia3 Bridge Build Script
# Compile C++ wrapper untuk ONNX Runtime

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
CPP_DIR="$SCRIPT_DIR"
BUILD_DIR="$CPP_DIR/build"

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

echo -e "${GREEN}=== Maia3 Bridge Build Script ===${NC}"

# Check if NDK is available
if [ -z "$NDK_PATH" ]; then
    echo -e "${YELLOW}Warning: NDK_PATH not set, trying to detect...${NC}"
    
    # Try common NDK locations
    if [ -d "$HOME/Android/Sdk/ndk/r25b" ]; then
        NDK_PATH="$HOME/Android/Sdk/ndk/r25b"
    elif [ -d "$HOME/Android/Sdk/ndk-bundle" ]; then
        NDK_PATH="$HOME/Android/Sdk/ndk-bundle"
    else
        echo -e "${RED}Error: NDK not found. Set NDK_PATH environment variable${NC}"
        exit 1
    fi
    echo -e "${GREEN}Using NDK: $NDK_PATH${NC}"
fi

# Check if ONNX Runtime is available
if [ -z "$ONNXRUNTIME_PATH" ]; then
    echo -e "${YELLOW}Warning: ONNXRUNTIME_PATH not set, trying to detect...${NC}"
    
    if [ -d "/usr/local/include/onnxruntime" ]; then
        ONNXRUNTIME_PATH="/usr/local"
    elif [ -d "/usr/include/onnxruntime" ]; then
        ONNXRUNTIME_PATH="/usr"
    else
        echo -e "${YELLOW}Warning: ONNX Runtime not found. Install with: pkg install onnxruntime-dev${NC}"
        ONNXRUNTIME_PATH=""
    fi
    if [ ! -z "$ONNXRUNTIME_PATH" ]; then
        echo -e "${GREEN}Using ONNX Runtime: $ONNXRUNTIME_PATH${NC}"
    fi
fi

# Create build directory
echo -e "${GREEN}Creating build directory...${NC}"
mkdir -p "$BUILD_DIR"
cd "$BUILD_DIR"

# Configure CMake
echo -e "${GREEN}Configuring CMake...${NC}"

CMAKE_ARGS="-DCMAKE_TOOLCHAIN_FILE=$NDK_PATH/build/cmake/android.toolchain.cmake"
CMAKE_ARGS="$CMAKE_ARGS -DANDROID_ABI=arm64-v8a"
CMAKE_ARGS="$CMAKE_ARGS -DANDROID_PLATFORM=android-21"
CMAKE_ARGS="$CMAKE_ARGS -DCMAKE_BUILD_TYPE=Release"

if [ ! -z "$ONNXRUNTIME_PATH" ]; then
    CMAKE_ARGS="$CMAKE_ARGS -DONNXRUNTIME_PATH=$ONNXRUNTIME_PATH"
fi

cmake $CMAKE_ARGS "$CPP_DIR"

# Build
echo -e "${GREEN}Building...${NC}"
cmake --build . --config Release --parallel $(nproc)

# Check if build succeeded
if [ -f "$BUILD_DIR/libmaia3.so" ]; then
    echo -e "${GREEN}✓ Build successful!${NC}"
    echo -e "${GREEN}Output: $BUILD_DIR/libmaia3.so${NC}"
    echo ""
    echo -e "${YELLOW}Next steps:${NC}"
    echo "1. Copy libmaia3.so to native library directory:"
    echo "   mkdir -p $PROJECT_ROOT/libs/arm64-v8a"
    echo "   cp $BUILD_DIR/libmaia3.so $PROJECT_ROOT/libs/arm64-v8a/"
    echo ""
    echo "2. Or push to device:"
    echo "   adb push $BUILD_DIR/libmaia3.so /data/data/<package>/lib/"
else
    echo -e "${RED}✗ Build failed!${NC}"
    exit 1
fi
