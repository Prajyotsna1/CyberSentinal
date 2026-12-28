#include <asm/hwcap.h>
#include <sys/auxv.h>
#include "llamafile/sgemm.h"

extern "C" decltype(llamafile_sgemm) cs_fp16_sgemm;

// GGML falls back to its portable implementation when the kernel declines.
extern "C" bool llamafile_sgemm(const ggml_compute_params *params,
        int64_t m, int64_t n, int64_t k, const void *a, int64_t lda,
        const void *b, int64_t ldb, void *c, int64_t ldc, int ta, int tb, int tc) {
    constexpr unsigned long fp16 = HWCAP_FPHP | HWCAP_ASIMDHP;
    static const bool supported = (getauxval(AT_HWCAP) & fp16) == fp16;
    return supported && cs_fp16_sgemm(params, m, n, k, a, lda, b, ldb, c, ldc, ta, tb, tc);
}
