cmake_minimum_required(VERSION 3.22.1)

project(overdrive_discord LANGUAGES CXX)

find_package(discord_partner_sdk REQUIRED CONFIG)
find_library(android_log log REQUIRED)

add_library(overdrive_discord SHARED discord_bridge.cpp)
target_compile_features(overdrive_discord PRIVATE cxx_std_20)
target_link_libraries(overdrive_discord PRIVATE
    discord_partner_sdk::discord_partner_sdk
    ${android_log}
)
