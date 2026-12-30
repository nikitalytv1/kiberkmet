#pragma once
#include <cstdint>
#include <string>
#include <utility>

#include "sha256.h"

// Ali se hash začne z vsaj difficulty ničlami.
inline bool meetsDifficulty(const std::string& hash, int difficulty) {
    if (difficulty <= 0) return true;
    const size_t zeros = static_cast<size_t>(difficulty);
    return hash.size() >= zeros && hash.find_first_not_of('0') >= zeros;
}

struct Block {
    uint64_t index = 0;
    std::string data;
    int64_t timestamp = 0;      // sekunde od 1. 1. 1970
    std::string prevHash;       // pri genesis bloku "0"
    int difficulty = 0;         // število začetnih ničel v hashu
    uint64_t nonce = 0;
    std::string hash;

    Block() = default;

    // Blok z ze znanim hashem
    Block(uint64_t index, std::string data, int64_t timestamp, std::string prevHash,
          int difficulty, uint64_t nonce, std::string hash)
        : index(index), data(std::move(data)), timestamp(timestamp),
          prevHash(std::move(prevHash)), difficulty(difficulty), nonce(nonce),
          hash(std::move(hash)) {}

    // hash = SHA256(indeks + podatek + casovna_značka + hash_prejsnjega_bloka + tezavnost + zeton)
    static std::string computeHash(uint64_t index, const std::string& data, int64_t timestamp,
                                   const std::string& prevHash, int difficulty, uint64_t nonce) {
        std::string input;
        input.reserve(data.size() + prevHash.size() + 64);
        input += std::to_string(index);
        input += data;
        input += std::to_string(timestamp);
        input += prevHash;
        input += std::to_string(difficulty);
        input += std::to_string(nonce);
        return sha256(input);
    }

    // Hash, izracunan iz trenutnih polj bloka
    std::string calculateHash() const {
        return computeHash(index, data, timestamp, prevHash, difficulty, nonce);
    }

    bool isValid(const Block& previous) const {
        return index > previous.index && index == previous.index + 1
            && prevHash == previous.hash
            && hash == calculateHash();
    }
};
