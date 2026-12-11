cmake_minimum_required(VERSION 3.10)
project(maia3_bridge)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Find ONNX Runtime
find_package(ONNXRuntime REQUIRED)

# Create executable
add_executable(libmaia3.so
    maia3_bridge.cpp
)

# Link libraries
target_link_libraries(libmaia3.so
    PRIVATE
    ONNXRuntime::ONNXRuntime
)

# Include directories
target_include_directories(libmaia3.so
    PRIVATE
    ${ONNXRUNTIME_INCLUDE_DIRS}
)
