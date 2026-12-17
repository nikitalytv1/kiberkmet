#include <iostream>
#include "sha256.h"

static bool check(const std::string& in, const std::string& expected) {
    bool ok = sha256(in) == expected;
    std::cout << (ok ? "OK   " : "FAIL ") << "\"" << in << "\"\n";
    return ok;
}

int main() {
    bool ok = true;
    ok &= check("", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    ok &= check("abc", "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    ok &= check("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq",
                "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1");
    return ok ? 0 : 1;
}