// Host-only regression for Android CPU feature dispatch. Run each mask in a
// fresh process so the production capability cache is initialized exactly once.
#include <cassert>
#include <cstdlib>
#include "llamafile/sgemm.h"

static unsigned long features;
static int probes, calls;

unsigned long getauxval(unsigned long tag) {
    assert(tag == 16);
    ++probes;
    return features;
}

extern "C" bool cs_fp16_sgemm(const ggml_compute_params *, int64_t m, int64_t n, int64_t k,
        const void *, int64_t lda, const void *, int64_t ldb, void *, int64_t ldc,
        int ta, int tb, int tc) {
    ++calls;
    assert(m == 10 && n == 11 && k == 12 && lda == 13 && ldb == 14 && ldc == 15);
    assert(ta == 1 && tb == 2 && tc == 3);
    return calls == 1; // The accelerated implementation can also decline an operation.
}

int main(int argc, char **argv) {
    assert(argc == 2);
    features = std::strtoul(argv[1], nullptr, 10);
    auto invoke = [] {
        return llamafile_sgemm(nullptr, 10, 11, 12, nullptr, 13, nullptr, 14, nullptr, 15, 1, 2, 3);
    };
    const bool supported = (features & 3) == 3;
    assert(invoke() == supported);
    assert(!invoke());
    assert(probes == 1 && calls == (supported ? 2 : 0));
}
