cmake_minimum_required(VERSION 3.10)
project(maia3_bridge)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Add source files
set(SOURCES
    maia3_bridge.cpp
)

# Create shared library
add_library(maia3 SHARED ${SOURCES})

# Optional: Include ONNX Runtime if available
find_package(ONNXRuntime QUIET)
if(ONNXRuntime_FOUND)
    target_link_libraries(maia3 PRIVATE ONNXRuntime::ONNXRuntime)
    target_include_directories(maia3 PRIVATE ${ONNXRUNTIME_INCLUDE_DIRS})
    target_compile_definitions(maia3 PRIVATE USE_ONNXRUNTIME=1)
else()
    message(STATUS "ONNX Runtime not found - building with placeholder implementation")
endif()

# Platform-specific settings
if(ANDROID)
    set_target_properties(maia3 PROPERTIES
        SOVERSION 1
        VERSION 1.0.0
    )
endif()

# Set output directory
set_target_properties(maia3 PROPERTIES
    LIBRARY_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/lib"
)
