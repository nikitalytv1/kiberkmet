#include <mpi.h>

#include <cstdlib>
#include <ctime>
#include <iostream>

#include "blockchain.h"
#include "mpi_miner.h"

static int64_t sharedNow() {
    int64_t now = static_cast<int64_t>(std::time(nullptr));
    MPI_Bcast(&now, 1, MPI_INT64_T, 0, MPI_COMM_WORLD);
    return now;
}

int main(int argc, char** argv) {
    MPI_Init(&argc, &argv);
    int rank = 0, size = 1;
    MPI_Comm_rank(MPI_COMM_WORLD, &rank);
    MPI_Comm_size(MPI_COMM_WORLD, &size);

    const int blocks = argc > 1 ? std::atoi(argv[1]) : 10;
    const int difficulty = argc > 2 ? std::atoi(argv[2]) : 4;

    Blockchain chain(difficulty, sharedNow());
    if (rank == 0) std::cout << "Procesov: " << size << std::endl;

    const double start = MPI_Wtime();
    for (int i = 0; i < blocks; ++i) {
        const Block prev = chain.last();
        const double blockStart = MPI_Wtime();
        const Block block = mineMpi(prev.index + 1, "Blok " + std::to_string(prev.index + 1),
                                    sharedNow(), prev.hash, chain.nextDifficulty());
        if (!chain.add(block)) {
            std::cerr << "Neveljaven blok " << block.index << std::endl;
            MPI_Abort(MPI_COMM_WORLD, 1);
        }
        if (rank == 0)
            std::cout << "blok " << block.index << "  tezavnost " << block.difficulty
                      << "  nonce " << block.nonce << "  cas " << MPI_Wtime() - blockStart
                      << " s  hash " << block.hash.substr(0, 16) << "..." << std::endl;
    }

    if (rank == 0)
        std::cout << "Skupni cas: " << MPI_Wtime() - start << " s, veriga "
                  << (chain.isValid() ? "veljavna" : "NEVELJAVNA") << std::endl;

    MPI_Finalize();
    return 0;
}