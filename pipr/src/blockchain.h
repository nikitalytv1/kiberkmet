#pragma once
#include <cstdint>
#include <ctime>
#include <vector>

#include "block.h"

class Blockchain {
public:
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

    bool add(const Block& block) {
        if (!block.isValid(last())) return false;
        chain_.push_back(block);
        return true;
    }

private:
    std::vector<Block> chain_;
};
