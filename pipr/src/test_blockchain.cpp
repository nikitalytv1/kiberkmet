#include <iostream>
#include "blockchain.h"

static int failures = 0;

static void check(bool ok, const char* name) {
    std::cout << (ok ? "OK   " : "FAIL ") << name << "\n";
    if (!ok) ++failures;
}

int main() {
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

    Block next(1, "podatek", 1700000010, g.hash, 2, 0, "");
    next.hash = next.calculateHash();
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

    Block third(2, "drugi podatek", 1700000020, next.hash, 2, 0, "");
    third.hash = third.calculateHash();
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
