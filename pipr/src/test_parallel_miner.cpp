#include <iostream>
#include "blockchain.h"
#include "parallel_miner.h"

static int failures = 0;

static void check(bool ok, const std::string& name) {
    std::cout << (ok ? "OK   " : "FAIL ") << name << "\n";
    if (!ok) ++failures;
}

int main() {
    std::cout << "Samodejno izbrano stevilo niti: " << defaultThreadCount() << "\n";
    check(threadsPerProcess(8, 1, 8) == 8, "one process uses all available cores");
    check(threadsPerProcess(8, 2, 8) == 4, "two local processes share eight cores");
    check(threadsPerProcess(8, 2, 2) == 2, "respect CPU affinity");
    check(threadsPerProcess(4, 8, 4) == 1, "at least one thread per process");
    check(threadsPerProcess(0, 1, 0) == 1, "unknown CPU count falls back to one");

    check(meetsDifficulty("00ab", 2), "two zeros meet difficulty 2");
    check(!meetsDifficulty("00ab", 3), "two zeros do not meet difficulty 3");
    check(meetsDifficulty("ab", 0), "any hash meets difficulty 0");
    check(meetsDifficulty(std::string(64, '0'), 64), "all zeros meet difficulty 64");

    Blockchain chain(3, 1700000000);
    const Block& g = chain.last();

    // Ena nit preverja nonce po vrsti, zato mora najti najmanjšega.
    const Block first = mineParallel(1, "podatek", 1700000010, g.hash, 3, 1);
    bool smallest = true;
    for (uint64_t n = 0; n < first.nonce; ++n)
        if (meetsDifficulty(Block::computeHash(1, "podatek", 1700000010, g.hash, 3, n), 3)) smallest = false;
    check(smallest, "one thread finds the smallest nonce");

    // Več niti kot jeder poveča možnost, da rešitev hkrati najde več niti.
    for (unsigned threads : {1u, 2u, 3u, 8u, 64u}) {
        bool ok = true;
        for (int i = 0; i < 50; ++i) {
            const Block b = mineParallel(1, "podatek" + std::to_string(i), 1700000010, g.hash, 2, threads);
            ok = ok && b.isValid(g) && meetsDifficulty(b.hash, 2);
        }
        check(ok, "50 valid blocks with " + std::to_string(threads) + " threads");
    }

    const Block easy = mineParallel(1, "podatek", 1700000010, g.hash, 0, 8);
    check(easy.isValid(g), "difficulty 0 with 8 threads");
    check(mineParallel(1, "podatek", 1700000010, g.hash, 1, 0).isValid(g), "0 threads falls back to one");

    for (int i = 0; i < 12; ++i) {
        const Block& prev = chain.last();
        if (!chain.add(mineParallel(prev.index + 1, "podatek", prev.timestamp + 10, prev.hash,
                                    chain.nextDifficulty()))) ++failures;
    }
    check(chain.size() == 13 && chain.isValid(), "mined chain is valid");

    return failures == 0 ? 0 : 1;
}
