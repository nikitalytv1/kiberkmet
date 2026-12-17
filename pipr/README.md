# PIPR – rudarjenje blokov (C++)

## Zahteve
- CMake >= 3.16 in C++17 prevajalnik
- macOS: `brew install cmake open-mpi`
- Linux: `sudo apt install cmake g++ libopenmpi-dev`
- Windows: Visual Studio (C++) ali CLion; MPI: MS-MPI (potreben šele za MPI del)

## Prevajanje
    cmake -B build
    cmake --build build --config Release

## Zagon
macOS/Linux:

    ./build/pipr
    ./build/test_sha256
    ./build/test_block
    ./build/test_blockchain

Windows (Visual Studio):

    build\Release\pipr.exe
    build\Release\test_sha256.exe
    build\Release\test_block.exe
    build\Release\test_blockchain.exe
