#include <iostream>
#include "block.h"

static int failures = 0;

static void check(bool ok, const char* name) {
    std::cout << (ok ? "OK   " : "FAIL ") << name << "\n";
    if (!ok) ++failures;
}

int main() {
    const std::string zeros(64, '0');
    Block b(1, "podatek", 1700000000, zeros, 4, 42, "");

    // Pricakovana vrednost: SHA256("1" "podatek" "1700000000" + 64x"0" + "4" "42")
    const std::string expected = "3c5ad384d37ad7cb31b6da918ac5295166608797c34665595aadccf825f17839";
    check(b.calculateHash() == expected, "calculateHash matches reference");
    check(Block::computeHash(1, "podatek", 1700000000, zeros, 4, 42) == expected,
          "computeHash matches reference");
    check(b.calculateHash().size() == 64, "hash has 64 hex chars");

    Block c = b;
    c.nonce = 43;
    check(c.calculateHash() != b.calculateHash(), "different nonce -> different hash");

    Block d = b;
    d.data = "drugi podatek";
    check(d.calculateHash() != b.calculateHash(), "different data -> different hash");

    b.hash = "xyz";
    check(b.calculateHash() == expected, "stored hash does not affect calculation");

    return failures == 0 ? 0 : 1;
}
