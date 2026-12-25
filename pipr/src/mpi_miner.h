#pragma once
#include <mpi.h>

#include <cstdint>
#include <string>

#include "block.h"
#include "parallel_miner.h"

// Koliko zetonov preveri vsak proces preden se procesi uskladijo
constexpr uint64_t MPI_BATCH = 1000;

inline Block mineMpi(uint64_t index, const std::string& data, int64_t timestamp,
                     const std::string& prevHash, int difficulty, MPI_Comm comm = MPI_COMM_WORLD) {
    int rank = 0, size = 1;
    MPI_Comm_rank(comm, &rank);
    MPI_Comm_size(comm, &size);

    uint64_t nonce = static_cast<uint64_t>(rank);
    while (true) {
        uint64_t found = UINT64_MAX;  // UINT64_MAX - nisem nasel
        for (uint64_t i = 0; i < MPI_BATCH; ++i, nonce += size) {
            std::string hash = Block::computeHash(index, data, timestamp, prevHash, difficulty, nonce);
            if (meetsDifficulty(hash, difficulty)) {
                found = nonce;
                break;
            }
        }

        uint64_t best = UINT64_MAX;
        MPI_Allreduce(&found, &best, 1, MPI_UINT64_T, MPI_MIN, comm);
        if (best != UINT64_MAX)
            return Block(index, data, timestamp, prevHash, difficulty, best,
                         Block::computeHash(index, data, timestamp, prevHash, difficulty, best));
    }
}