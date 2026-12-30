#pragma once
#include <algorithm>
#include <cstdint>
#include <ctime>
#include <stdexcept>
#include <utility>
#include <vector>

#include "block.h"

class Blockchain {
public:
    static constexpr int64_t BLOCK_GENERATION_INTERVAL = 10;      // ciljni čas bloka v sekundah
    static constexpr int64_t DIFFICULTY_ADJUSTMENT_INTERVAL = 10; // prilagoditev na toliko blokov
    static constexpr int MAX_DIFFICULTY = 64;                     // hash ima 64 šestnajstiških znakov

    // Pod minDifficulty težavnost ne pade, tudi če bloki prihajajo redko.
    explicit Blockchain(int initialDifficulty = 1,
                        int64_t genesisTimestamp = static_cast<int64_t>(std::time(nullptr)),
                        int minDifficulty = 0)
        : minDifficulty_(minDifficulty) {
        Block genesis(0, "Genesis block", genesisTimestamp, "0", initialDifficulty, 0, "");
        genesis.hash = genesis.calculateHash();
        chain_.push_back(genesis);
    }

    // Nadaljuje shranjeno verigo; neveljavne ne sprejme.
    explicit Blockchain(std::vector<Block> blocks, int minDifficulty = 0)
        : chain_(std::move(blocks)), minDifficulty_(minDifficulty) {
        if (!isValid()) throw std::invalid_argument("Veriga ni veljavna");
    }

    const Block& last() const { return chain_.back(); }
    const Block& at(size_t i) const { return chain_.at(i); }
    size_t size() const { return chain_.size(); }
    const std::vector<Block>& blocks() const { return chain_; }

    bool isValid() const { return isValid(chain_, minDifficulty_); }

    static bool isValid(const std::vector<Block>& blocks, int minDifficulty = 0) {
        return !blocks.empty() && firstInvalid(blocks, minDifficulty) == blocks.size();
    }

    // Indeks prvega neveljavnega bloka; če so veljavni vsi, vrne število blokov.
    static size_t firstInvalid(const std::vector<Block>& blocks, int minDifficulty = 0) {
        if (blocks.empty()) return 0;

        // Prvi blok nima predhodnika, zato ga preverimo posebej.
        const Block& genesis = blocks.front();
        if (genesis.index != 0 || genesis.prevHash != "0" ||
            genesis.hash != genesis.calculateHash()) return 0;

        for (size_t i = 1; i < blocks.size(); ++i) {
            if (!isNext(blocks, i, blocks[i], minDifficulty)) return i;
        }
        return blocks.size();
    }

    // Sprejme samo pravilno povezan blok, ki je tudi res narudarjen s trenutno težavnostjo.
    bool add(const Block& block) {
        if (!isNext(chain_, chain_.size(), block, minDifficulty_)) return false;
        chain_.push_back(block);
        return true;
    }

    // Težavnost, s katero je treba rudariti naslednji blok.
    // Spremeni se samo na vsakih DIFFICULTY_ADJUSTMENT_INTERVAL blokov.
    int nextDifficulty() const { return nextDifficulty(chain_, chain_.size(), minDifficulty_); }

private:
    // Težavnost, ki sledi prvim count blokom.
    static int nextDifficulty(const std::vector<Block>& blocks, size_t count, int minDifficulty) {
        const Block& latest = blocks[count - 1];
        if (latest.index == 0 || latest.index % DIFFICULTY_ADJUSTMENT_INTERVAL != 0)
            return latest.difficulty;

        const Block& adjustment = blocks[count - DIFFICULTY_ADJUSTMENT_INTERVAL];
        const int64_t expected = BLOCK_GENERATION_INTERVAL * DIFFICULTY_ADJUSTMENT_INTERVAL;
        const int64_t actual = latest.timestamp - adjustment.timestamp;

        if (actual < expected / 2) return std::min(adjustment.difficulty + 1, MAX_DIFFICULTY);
        if (actual > expected * 2) return std::max(adjustment.difficulty - 1, minDifficulty);
        return adjustment.difficulty;
    }

    // Ali je block veljavno nadaljevanje prvih count blokov.
    static bool isNext(const std::vector<Block>& blocks, size_t count, const Block& block, int minDifficulty) {
        return block.isValid(blocks[count - 1])
            && block.difficulty == nextDifficulty(blocks, count, minDifficulty)
            && meetsDifficulty(block.hash, block.difficulty);
    }

    std::vector<Block> chain_;
    int minDifficulty_ = 0;
};
