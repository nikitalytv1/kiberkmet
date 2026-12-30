#include <iostream>
#include "blockchain.h"
#include "parallel_miner.h"
#include "sequential_miner.h"

static int failures = 0;

static void check(bool ok, const std::string& name) {
    std::cout << (ok ? "OK   " : "FAIL ") << name << "\n";
    if (!ok) ++failures;
}

int main() {
    Blockchain chain(3, 1700000000);
    const Block& g = chain.last();

    const Block b = mineSequential(1, "podatek", 1700000010, g.hash, 3);
    check(b.isValid(g), "mined block is valid");
    check(meetsDifficulty(b.hash, 3), "hash meets difficulty 3");
    check(b.hash.rfind("000", 0) == 0, "hash starts with three zeros");

    // Najden mora biti najmanjsi nonce
    bool smallest = true;
    for (uint64_t n = 0; n < b.nonce; ++n)
        if (meetsDifficulty(Block::computeHash(1, "podatek", 1700000010, g.hash, 3, n), 3))
            smallest = false;
    check(smallest, "finds the smallest nonce");

    const Block easy = mineSequential(1, "podatek", 1700000010, g.hash, 0);
    check(easy.nonce == 0 && easy.isValid(g), "difficulty 0 uses nonce 0");

    const Block par = mineParallel(1, "podatek", 1700000010, g.hash, 3, 1);
    check(par.nonce == b.nonce && par.hash == b.hash, "same result as parallel with 1 thread");

    for (int i = 0; i < 12; ++i) {
        const Block& prev = chain.last();
        if (!chain.add(mineSequential(prev.index + 1, "podatek", prev.timestamp + 10, prev.hash,
                                      chain.nextDifficulty()))) ++failures;
    }
    check(chain.size() == 13 && chain.isValid(), "mined chain is valid");

    return failures == 0 ? 0 : 1;
}