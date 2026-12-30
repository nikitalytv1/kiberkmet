cmake_minimum_required(VERSION 3.16)
project(pipr CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Meritve delamo v Release!!!
if(NOT CMAKE_BUILD_TYPE AND NOT CMAKE_CONFIGURATION_TYPES)
    set(CMAKE_BUILD_TYPE Release)
endif()

find_package(Threads REQUIRED)
find_package(MPI)

if(MPI_CXX_FOUND)
    add_executable(pipr src/main.cpp)
    target_link_libraries(pipr PRIVATE MPI::MPI_CXX Threads::Threads)
    add_executable(test_mpi_miner src/test_mpi_miner.cpp)
    target_link_libraries(test_mpi_miner PRIVATE MPI::MPI_CXX Threads::Threads)
else()
    message(STATUS "MPI ni najden: pipr in test_mpi_miner se ne prevedeta")
endif()

# Program za zaledje; deluje brez MPI
add_executable(rudar src/rudar.cpp)
target_link_libraries(rudar PRIVATE Threads::Threads)

add_executable(test_sha256 src/test_sha256.cpp)
add_executable(test_block src/test_block.cpp)
add_executable(test_blockchain src/test_blockchain.cpp)
target_link_libraries(test_blockchain PRIVATE Threads::Threads)
add_executable(test_parallel_miner src/test_parallel_miner.cpp)
target_link_libraries(test_parallel_miner PRIVATE Threads::Threads)
add_executable(test_sequential_miner src/test_sequential_miner.cpp)
target_link_libraries(test_sequential_miner PRIVATE Threads::Threads)
