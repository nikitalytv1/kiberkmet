#pragma once
#include <algorithm>
#include <bitset>
#include <charconv>
#include <cstdlib>
#include <cstring>
#include <thread>

#ifdef _WIN32
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#elif defined(__linux__)
#include <sched.h>
#endif

// Upoštevamo le procese MPI na tem vozlišču.
inline unsigned localProcessCount() {
    for (const char* key : {"OMPI_COMM_WORLD_LOCAL_SIZE", "MPI_LOCALNRANKS", "MV2_COMM_WORLD_LOCAL_SIZE"}) {
        const char* value = std::getenv(key);
        if (!value) continue;
        const char* end = value + std::strlen(value);
        unsigned count = 0;
        auto result = std::from_chars(value, end, count);
        if (result.ec == std::errc{} && result.ptr == end && count > 0) return count;
    }
    return 1;
}

// Proces je lahko omejen na podmnožico logičnih jeder.
inline unsigned availableCpus() {
#ifdef _WIN32
    DWORD_PTR mask, systemMask;
    if (GetProcessAffinityMask(GetCurrentProcess(), &mask, &systemMask) && mask)
        return static_cast<unsigned>(std::bitset<sizeof(mask) * 8>(mask).count());
#elif defined(__linux__)
    cpu_set_t mask;
    if (sched_getaffinity(0, sizeof(mask), &mask) == 0) return CPU_COUNT(&mask);
#endif
    return std::thread::hardware_concurrency();
}

inline unsigned threadsPerProcess(unsigned cores, unsigned processes, unsigned allowed) {
    const unsigned share = cores / std::max(1u, processes);
    return std::max(1u, std::min(share, allowed));
}

inline unsigned defaultThreadCount() {
    return threadsPerProcess(std::thread::hardware_concurrency(), localProcessCount(), availableCpus());
}
