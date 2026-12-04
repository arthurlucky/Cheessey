cmake_minimum_required(VERSION 3.22.1)

project(cheessey LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_package(shadowhook REQUIRED CONFIG)

add_library(cheessey SHARED
        core/jni.cpp
        net/ssl.cpp
        ads/dns.cpp
        engine/cee.cpp)

target_include_directories(cheessey PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})

target_compile_options(cheessey PRIVATE -fvisibility=hidden -Wall -Wextra -Wno-unused-parameter -O2)

target_link_libraries(cheessey PRIVATE shadowhook::shadowhook log)

if (NOT CMAKE_BUILD_TYPE STREQUAL "Debug")
    target_link_options(cheessey PRIVATE -Wl,--strip-all)
endif()
