package com.indexer.evm.api;

import com.indexer.evm.provider.BlockchainDataProvider;
import com.indexer.evm.repository.ContractRepository;
import com.indexer.operational.ApiResponse;
import com.indexer.operational.ChainRegistry;
import com.indexer.operational.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/evm/{chain}/contract/{addr}")
@RequiredArgsConstructor
public class ContractController {

    private final ChainRegistry chainRegistry;
    private final ContractRepository contractRepo;
    private final BlockchainDataProvider provider;
    private final NamedParameterJdbcTemplate jdbc;

    @GetMapping
    public ResponseEntity<ApiResponse<?>> getContract(
            @PathVariable String chain, @PathVariable String addr) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var contract = contractRepo.findByAddress(chainId, addr.toLowerCase())
            .orElseThrow(() -> ResourceNotFoundException.of("Contract", addr));
        return ResponseEntity.ok(ApiResponse.ok(contract));
    }

    @GetMapping("/abi")
    public ResponseEntity<ApiResponse<?>> getAbi(
            @PathVariable String chain, @PathVariable String addr) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var contract = contractRepo.findByAddress(chainId, addr.toLowerCase())
            .orElseThrow(() -> ResourceNotFoundException.of("Contract", addr));
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "tokenAddr",    addr.toLowerCase(),
            "isVerified",   contract.isVerified(),
            "abi",          contract.abiJson() != null ? contract.abiJson() : "[]",
            "verifySource", contract.verifySource() != null ? contract.verifySource() : "none"
        )));
    }

    @GetMapping("/source")
    public ResponseEntity<ApiResponse<?>> getSource(
            @PathVariable String chain, @PathVariable String addr) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var contract = contractRepo.findByAddress(chainId, addr.toLowerCase())
            .orElseThrow(() -> ResourceNotFoundException.of("Contract", addr));
        if (!contract.isVerified() || contract.sourceCode() == null) {
            throw ResourceNotFoundException.of("Verified source for contract", addr);
        }
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "address",     addr.toLowerCase(),
            "sourceCode",  contract.sourceCode(),
            "compilerVer", contract.compilerVer() != null ? contract.compilerVer() : "",
            "optimization",contract.optimization() != null ? contract.optimization() : "",
            "verifiedAt",  contract.verifiedAt() != null ? contract.verifiedAt().toString() : ""
        )));
    }

    @GetMapping("/bytecode")
    public ResponseEntity<ApiResponse<?>> getBytecode(
            @PathVariable String chain, @PathVariable String addr) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        // Prefer stored bytecode; fall back to live provider call.
        String bytecode = contractRepo.findByAddress(chainId, addr.toLowerCase())
            .map(c -> c.bytecode())
            .filter(b -> b != null && !b.isBlank())
            .orElseGet(() -> provider.getRawBytecode(chainId, addr.toLowerCase()));
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "address",  addr.toLowerCase(),
            "bytecode", bytecode
        )));
    }

    @GetMapping("/decompiled")
    public ResponseEntity<ApiResponse<?>> getDecompiled(
            @PathVariable String chain, @PathVariable String addr) {
        // Decompilation is a best-effort approximation (like decompiling a .class file).
        // Real implementation would integrate with a decompiler service (e.g., Panoramix).
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "address", addr.toLowerCase(),
            "status",  "NOT_AVAILABLE",
            "note",    "Decompilation service not yet integrated. Original bytecode available at /bytecode."
        )));
    }

    @GetMapping("/creation")
    public ResponseEntity<ApiResponse<?>> getCreation(
            @PathVariable String chain, @PathVariable String addr) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var contract = contractRepo.findByAddress(chainId, addr.toLowerCase())
            .orElseThrow(() -> ResourceNotFoundException.of("Contract", addr));
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "address",       addr.toLowerCase(),
            "creationTx",    contract.creationTx() != null ? contract.creationTx() : "",
            "creatorAddr",   contract.creatorAddr() != null ? contract.creatorAddr() : "",
            "creationBlock", contract.creationBlock()
        )));
    }

    @PostMapping("/verify")
    public ResponseEntity<ApiResponse<?>> submitVerification(
            @PathVariable String chain, @PathVariable String addr,
            @RequestBody Map<String, Object> body) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        String jobId = UUID.randomUUID().toString();
        String sql = """
            INSERT INTO verification_jobs (job_id, chain_id, address, status, submitted_src, compiler_ver)
            VALUES (:jobId, :chainId, :address, 'pending', :src, :compilerVer)
            """;
        jdbc.update(sql, new MapSqlParameterSource()
            .addValue("jobId",       jobId)
            .addValue("chainId",     chainId)
            .addValue("address",     addr.toLowerCase())
            .addValue("src",         (String) body.get("sourceCode"))
            .addValue("compilerVer", (String) body.getOrDefault("compilerVersion", "")));
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
            "jobId",  jobId,
            "status", "pending"
        )));
    }

    @GetMapping("/verify/{jobId}")
    public ResponseEntity<ApiResponse<?>> getVerificationStatus(
            @PathVariable String chain, @PathVariable String addr,
            @PathVariable String jobId) {
        long chainId = chainRegistry.requireBySlug(chain).chainId();
        var result = jdbc.query(
            "SELECT job_id, status, error_msg, created_at FROM verification_jobs WHERE job_id=:id",
            new MapSqlParameterSource("id", jobId),
            (rs, i) -> Map.of(
                "jobId",     rs.getString("job_id"),
                "status",    rs.getString("status"),
                "errorMsg",  rs.getString("error_msg") != null ? rs.getString("error_msg") : "",
                "createdAt", rs.getTimestamp("created_at").toInstant().toString()
            ));
        if (result.isEmpty()) {
            throw ResourceNotFoundException.of("Verification job", jobId);
        }
        return ResponseEntity.ok(ApiResponse.ok(result.getFirst()));
    }
}
