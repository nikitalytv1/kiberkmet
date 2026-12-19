#pragma once
#include <algorithm>
#include <cstdint>
#include <ctime>
#include <vector>

#include "block.h"

class Blockchain {
public:
    static constexpr int64_t BLOCK_GENERATION_INTERVAL = 10;      // ciljni čas bloka v sekundah
    static constexpr int64_t DIFFICULTY_ADJUSTMENT_INTERVAL = 10; // prilagoditev na toliko blokov
    static constexpr int MAX_DIFFICULTY = 64;                     // hash ima 64 šestnajstiških znakov

    explicit Blockchain(int initialDifficulty = 1,
                        int64_t genesisTimestamp = static_cast<int64_t>(std::time(nullptr))) {
        Block genesis(0, "Genesis block", genesisTimestamp, "0", initialDifficulty, 0, "");
        genesis.hash = genesis.calculateHash();
        chain_.push_back(genesis);
    }

    const Block& last() const { return chain_.back(); }
    const Block& at(size_t i) const { return chain_.at(i); }
    size_t size() const { return chain_.size(); }
    const std::vector<Block>& blocks() const { return chain_; }

    bool isValid() const { return isValid(chain_); }

    static bool isValid(const std::vector<Block>& blocks) {
        if (blocks.empty()) return false;

        // Prvi blok nima predhodnika, zato ga preverimo posebej.
        const Block& genesis = blocks.front();
        if (genesis.index != 0 || genesis.prevHash != "0" ||
            genesis.hash != genesis.calculateHash()) return false;

        for (size_t i = 1; i < blocks.size(); ++i) {
            if (!blocks[i].isValid(blocks[i - 1])) return false;
        }
        return true;
    }

    bool add(const Block& block) {
        if (!block.isValid(last())) return false;
        chain_.push_back(block);
        return true;
    }

    // Težavnost, s katero je treba rudariti naslednji blok.
    // Spremeni se samo na vsakih DIFFICULTY_ADJUSTMENT_INTERVAL blokov.
    int nextDifficulty() const {
        const Block& latest = last();
        if (latest.index == 0 || latest.index % DIFFICULTY_ADJUSTMENT_INTERVAL != 0)
            return latest.difficulty;

        const Block& adjustment = chain_[chain_.size() - DIFFICULTY_ADJUSTMENT_INTERVAL];
        const int64_t expected = BLOCK_GENERATION_INTERVAL * DIFFICULTY_ADJUSTMENT_INTERVAL;
        const int64_t actual = latest.timestamp - adjustment.timestamp;

        if (actual < expected / 2) return std::min(adjustment.difficulty + 1, MAX_DIFFICULTY);
        if (actual > expected * 2) return std::max(adjustment.difficulty - 1, 0);
        return adjustment.difficulty;
    }

private:
    std::vector<Block> chain_;
};
