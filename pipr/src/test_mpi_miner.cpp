#include <mpi.h>

#include <iostream>

#include "mpi_miner.h"
#include "sequential_miner.h"

int main(int argc, char** argv) {
    MPI_Init(&argc, &argv);
    int rank = 0;
    MPI_Comm_rank(MPI_COMM_WORLD, &rank);

    int failures = 0;
    for (int difficulty = 0; difficulty <= 4; ++difficulty) {
        const Block a = mineMpi(1, "podatek", 1700000010, "0", difficulty);
        const Block b = mineSequential(1, "podatek", 1700000010, "0", difficulty);
        const bool ok = a.nonce == b.nonce && a.hash == b.hash;
        if (!ok) ++failures;
        if (rank == 0)
            std::cout << (ok ? "OK   " : "FAIL ") << "difficulty " << difficulty
                      << ": same block as sequential" << std::endl;
    }

    MPI_Finalize();
    return failures == 0 ? 0 : 1;
}