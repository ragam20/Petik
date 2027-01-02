cmake_minimum_required(VERSION 3.22.1)
project(petik_input LANGUAGES CXX)

find_package(oboe REQUIRED CONFIG)
add_library(petik_input SHARED OboeInput.cpp)
target_compile_features(petik_input PRIVATE cxx_std_17)
target_link_libraries(petik_input PRIVATE oboe::oboe)
