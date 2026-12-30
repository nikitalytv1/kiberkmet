// Program, ki ga kliče zaledje, da dogodke zapiše v verigo blokov.
//
//   rudar nov [niti]   prva vrstica vhoda je podatek, sledi dosedanja veriga (lahko prazna);
//                      izpiše nove bloke (pri prazni verigi tudi genesis)
//   rudar preveri      na vhodu je veriga; izpiše OK ali indeks prvega neveljavnega bloka
//
// Blok je ena vrstica: indeks, čas, prejšnji hash, težavnost, žeton, hash in podatek, ločeni s
// tabulatorjem. Podatek je JSON, zato v njem ni ne tabulatorja ne nove vrstice.
#include <algorithm>
#include <cstdlib>
#include <ctime>
#include <exception>
#include <iostream>
#include <sstream>
#include <stdexcept>
#include <string>
#include <vector>

#include "blockchain.h"
#include "parallel_miner.h"

// Dogodki so redki, zato bi brez spodnje meje težavnost sčasoma padla na 0.
constexpr int MIN_DIFFICULTY = 4;

static bool readLine(std::string& line) {
    if (!std::getline(std::cin, line)) return false;
    if (!line.empty() && line.back() == '\r') line.pop_back();
    return true;
}

static Block parse(const std::string& line) {
    std::istringstream in(line);
    std::string field[6], data;
    for (std::string& f : field)
        if (!std::getline(in, f, '\t')) throw std::invalid_argument("Nepopoln blok");
    std::getline(in, data);
    return Block(std::stoull(field[0]), data, std::stoll(field[1]), field[2],
                 std::stoi(field[3]), std::stoull(field[4]), field[5]);
}

static std::vector<Block> readBlocks() {
    std::vector<Block> blocks;
    for (std::string line; readLine(line);)
        if (!line.empty()) blocks.push_back(parse(line));
    return blocks;
}

static void print(const Block& b) {
    std::cout << b.index << '\t' << b.timestamp << '\t' << b.prevHash << '\t' << b.difficulty
              << '\t' << b.nonce << '\t' << b.hash << '\t' << b.data << '\n';
}

static void mine(unsigned threads) {
    std::string data;
    if (!readLine(data) || data.empty()) throw std::invalid_argument("Manjka podatek");

    std::vector<Block> blocks = readBlocks();
    const int64_t now = static_cast<int64_t>(std::time(nullptr));
    const bool empty = blocks.empty();
    Blockchain chain = empty ? Blockchain(MIN_DIFFICULTY, now, MIN_DIFFICULTY)
                             : Blockchain(std::move(blocks), MIN_DIFFICULTY);
    if (empty) print(chain.last());

    const Block& prev = chain.last();
    const Block block = mineParallel(prev.index + 1, data, std::max(now, prev.timestamp), prev.hash,
                                     chain.nextDifficulty(), threads);
    if (!chain.add(block)) throw std::logic_error("Narudarjen blok ni veljaven");
    print(block);
}

int main(int argc, char** argv) {
    const std::string command = argc > 1 ? argv[1] : "";
    try {
        if (command == "nov") {
            const int threads = argc > 2 ? std::atoi(argv[2]) : 0;
            mine(threads > 0 ? static_cast<unsigned>(threads) : defaultThreadCount());
        } else if (command == "preveri") {
            const std::vector<Block> blocks = readBlocks();
            const size_t invalid = Blockchain::firstInvalid(blocks, MIN_DIFFICULTY);
            if (invalid == blocks.size()) std::cout << "OK\n";
            else std::cout << invalid << '\n';
        } else {
            std::cerr << "Uporaba: rudar nov [niti] | rudar preveri\n";
            return 2;
        }
    } catch (const std::exception& e) {
        std::cerr << e.what() << '\n';
        return 1;
    }
    return 0;
}
