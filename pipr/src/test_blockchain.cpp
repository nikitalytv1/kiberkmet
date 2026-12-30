#include <iostream>
#include "blockchain.h"
#include "sequential_miner.h"

static int failures = 0;

static void check(bool ok, const char* name) {
    std::cout << (ok ? "OK   " : "FAIL ") << name << "\n";
    if (!ok) ++failures;
}

// Doda count blokov, med katerimi preteče po step sekund.
static void addBlocks(Blockchain& chain, int count, int64_t step) {
    for (int i = 0; i < count; ++i) {
        const Block& prev = chain.last();
        if (!chain.add(mineSequential(prev.index + 1, "podatek", prev.timestamp + step, prev.hash,
                                      chain.nextDifficulty()))) ++failures;
    }
}

// Težavnost po prvih 10 blokih pri danem razmiku med bloki.
static int difficultyAfterInterval(int initial, int64_t step) {
    Blockchain chain(initial, 1700000000);
    addBlocks(chain, 10, step);
    return chain.nextDifficulty();
}

static void testDifficulty() {
    Blockchain chain(3, 1700000000);
    check(chain.nextDifficulty() == 3, "difficulty after genesis is initial");
    addBlocks(chain, 9, 1);
    check(chain.nextDifficulty() == 3, "difficulty unchanged before interval ends");
    addBlocks(chain, 1, 1);
    check(chain.nextDifficulty() == 4, "fast blocks increase difficulty by 1");
    addBlocks(chain, 1, 1);
    check(chain.last().difficulty == 4 && chain.nextDifficulty() == 4,
          "new difficulty holds until next interval");
    addBlocks(chain, 9, 30);
    check(chain.nextDifficulty() == 3, "slow blocks decrease difficulty by 1");

    // Med blokoma 1 in 10 je 9 razmikov; meji sta 50 s in 200 s.
    check(difficultyAfterInterval(3, 10) == 3, "on-target blocks keep difficulty");
    check(difficultyAfterInterval(3, 5) == 4, "45 s -> increase");
    check(difficultyAfterInterval(3, 6) == 3, "54 s -> keep");
    check(difficultyAfterInterval(3, 22) == 3, "198 s -> keep");
    check(difficultyAfterInterval(3, 23) == 2, "207 s -> decrease");
    check(difficultyAfterInterval(0, 30) == 0, "difficulty never below 0");
}

static void testProofOfWork() {
    Blockchain chain(2, 1700000000);
    const Block& g = chain.last();

    Block lazy(1, "podatek", 1700000010, g.hash, 2, 0, "");
    do {
        ++lazy.nonce;
        lazy.hash = lazy.calculateHash();
    } while (meetsDifficulty(lazy.hash, 2));
    check(!chain.add(lazy), "reject block without proof of work");
    check(!Blockchain::isValid({g, lazy}), "reject chain with block without proof of work");

    const Block easy = mineSequential(1, "podatek", 1700000010, g.hash, 1);
    check(!chain.add(easy), "reject block mined with wrong difficulty");
}

static void testStoredChain() {
    Blockchain chain(1, 1700000000, 1);
    addBlocks(chain, 25, 1000);
    check(chain.nextDifficulty() == 1, "difficulty not below given minimum");

    Blockchain restored(chain.blocks(), 1);
    addBlocks(restored, 1, 10);
    check(restored.size() == 27 && restored.isValid(), "continue stored chain");
    check(Blockchain::firstInvalid(restored.blocks(), 1) == 27, "no invalid block in valid chain");

    auto copy = chain.blocks();
    copy[7].data = "spremenjen podatek";
    check(Blockchain::firstInvalid(copy, 1) == 7, "find first invalid block");
    bool rejected = false;
    try {
        Blockchain broken(copy, 1);
    } catch (const std::invalid_argument&) {
        rejected = true;
    }
    check(rejected, "reject invalid stored chain");
}

int main() {
    testDifficulty();
    testProofOfWork();
    testStoredChain();

    Blockchain chain(2, 1700000000);

    check(chain.size() == 1, "new chain has only genesis block");
    check(chain.isValid(), "valid genesis-only chain");
    check(!Blockchain::isValid({}), "reject empty chain");

    const Block& g = chain.last();
    check(g.index == 0, "genesis index is 0");
    check(g.prevHash == "0", "genesis prevHash is \"0\"");
    check(g.difficulty == 2, "genesis has initial difficulty");
    check(g.timestamp == 1700000000, "genesis has given timestamp");
    check(g.hash.size() == 64, "genesis hash has 64 chars");
    check(g.hash == g.calculateHash(), "genesis hash matches recalculation");

    const Block next = mineSequential(1, "podatek", 1700000010, g.hash, 2);
    Block invalid = next;
    invalid.index = 2;
    invalid.hash = invalid.calculateHash();
    check(!chain.add(invalid), "reject skipped index");

    invalid = next;
    invalid.prevHash = "0";
    invalid.hash = invalid.calculateHash();
    check(!chain.add(invalid), "reject wrong previous hash");

    invalid = next;
    invalid.data = "spremenjen podatek";
    check(!chain.add(invalid), "reject hash mismatch after data change");
    check(chain.size() == 1, "rejected blocks are not added");

    check(chain.add(next), "accept valid block");

    check(chain.size() == 2, "size is 2 after add");
    check(chain.last().index == 1, "last block has index 1");
    check(chain.last().prevHash == chain.at(0).hash, "block 1 links to genesis hash");

    auto copy = chain.blocks();
    copy[0].prevHash = "xyz";
    copy[0].hash = copy[0].calculateHash();
    check(!Blockchain::isValid(copy), "reject wrong genesis previous hash");

    const Block third = mineSequential(2, "drugi podatek", 1700000020, next.hash, 2);
    if (!chain.add(third)) return 1;
    check(chain.isValid(), "valid three-block chain");

    // Spreminjamo kopijo, da izvirna veriga ostane nedotaknjena.
    copy = chain.blocks();
    copy[1].data = "spremenjen podatek";
    check(!Blockchain::isValid(copy), "reject modified middle block");
    copy[1].hash = copy[1].calculateHash();
    check(!Blockchain::isValid(copy), "reject broken link after recalculation");

    copy = chain.blocks();
    copy.back().hash = "xyz";
    check(!Blockchain::isValid(copy), "reject invalid last hash");

    return failures == 0 ? 0 : 1;
}
