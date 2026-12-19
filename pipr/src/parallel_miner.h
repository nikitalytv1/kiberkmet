#pragma once
#include <algorithm>
#include <atomic>
#include <cstdint>
#include <string>
#include <thread>
#include <vector>

#include "block.h"

// Ali se hash začne z vsaj difficulty ničlami.
inline bool meetsDifficulty(const std::string& hash, int difficulty) {
    if (difficulty <= 0) return true;
    const size_t zeros = static_cast<size_t>(difficulty);
    return hash.size() >= zeros && hash.find_first_not_of('0') >= zeros;
}

// Privzeto ena nit na logično jedro.
inline unsigned defaultThreadCount() {
    return std::max(1u, std::thread::hardware_concurrency());
}

// Večnitno iskanje žetona (Proof-of-Work).
// Pri N nitih nit t preverja nonce t, t + N, t + 2N, ... Območja se ne prekrivajo in skupaj
// pokrijejo vse vrednosti, niti pa si ne delijo števca. Prva nit, ki najde rešitev, ustavi ostale.
inline Block mineParallel(uint64_t index, const std::string& data, int64_t timestamp,
                          const std::string& prevHash, int difficulty,
                          unsigned threadCount = defaultThreadCount()) {
    threadCount = std::max(1u, threadCount);

    std::atomic<bool> found{false};
    Block result;

    auto search = [&](uint64_t start) {
        for (uint64_t nonce = start; !found.load(std::memory_order_relaxed); nonce += threadCount) {
            std::string hash = Block::computeHash(index, data, timestamp, prevHash, difficulty, nonce);
            if (!meetsDifficulty(hash, difficulty)) continue;

            // Rešitev lahko hkrati najde več niti; result zapiše samo prva.
            if (!found.exchange(true))
                result = Block(index, data, timestamp, prevHash, difficulty, nonce, std::move(hash));
            return;
        }
    };

    std::vector<std::thread> threads;
    threads.reserve(threadCount - 1);
    for (unsigned t = 1; t < threadCount; ++t) threads.emplace_back(search, t);
    search(0);  // klicoča nit dela kot nit 0
    for (std::thread& thread : threads) thread.join();

    return result;
}
