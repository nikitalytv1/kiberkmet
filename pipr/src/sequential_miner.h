#pragma once
#include <cstdint>
#include <string>

#include "block.h"
#include "parallel_miner.h"  // meetsDifficulty

// Proof-of-Work brez niti.
inline Block mineSequential(uint64_t index, const std::string& data, int64_t timestamp,
                            const std::string& prevHash, int difficulty) {
    for (uint64_t nonce = 0;; ++nonce) {
        std::string hash = Block::computeHash(index, data, timestamp, prevHash, difficulty, nonce);
        if (meetsDifficulty(hash, difficulty))
            return Block(index, data, timestamp, prevHash, difficulty, nonce, std::move(hash));
    }
}