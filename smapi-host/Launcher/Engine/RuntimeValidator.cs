#nullable enable
using System;
using System.Collections.Generic;
using System.IO;
using System.Security.Cryptography;

namespace Launcher.Engine;

public enum RuntimeCheckCategory
{
    Ok,
    DirectoryMissing,
    PermissionDenied,
    FileMissing,
    FileCorrupted,
    ArchitectureMismatch,
    ChecksumMismatch,
    Unknown
}

public enum IntegrityStatus
{
    VerifiedWithTrustedHash,
    UnverifiedNoTrustedHash,
    ChecksumMismatch,
    Corrupted,
    Missing,
    ArchitectureMismatch,
    PermissionDenied,
    Unknown
}

public sealed record RuntimeValidationResult(
    bool IsValid,
    IReadOnlyList<string> MissingFiles,
    IReadOnlyList<string> CorruptedFiles,
    string Summary,
    RuntimeCheckCategory Category = RuntimeCheckCategory.Ok,
    string? RepairHint = null,
    IReadOnlyDictionary<string, string>? ComputedSha256 = null,
    IntegrityStatus Integrity = IntegrityStatus.UnverifiedNoTrustedHash
);

/// <summary>
/// Validates critical SMAPI / game runtime directories, ARM64 ELF64 native libraries,
/// full PE + CLR (.NET assembly) headers, directory accessibility, and optional trusted SHA-256 digests.
/// Never claims integrity is cryptographically verified when no trusted SHA-256 is supplied.
/// </summary>
public sealed class RuntimeValidator
{
    private static readonly string[] RequiredSmapiFiles =
    {
        "StardewModdingAPI.dll",
        "StardewModdingAPI.Toolkit.dll",
        "StardewModdingAPI.Toolkit.CoreInterfaces.dll"
    };

    public static string ComputeSha256Hex(string filePath)
    {
        using var stream = File.OpenRead(filePath);
        byte[] hash = SHA256.HashData(stream);
        return Convert.ToHexString(hash);
    }

    public RuntimeValidationResult ValidateSmapiDirectory(
        string? smapiDirPath,
        IReadOnlyDictionary<string, string>? trustedSha256 = null)
    {
        if (string.IsNullOrWhiteSpace(smapiDirPath) || !Directory.Exists(smapiDirPath))
        {
            return new RuntimeValidationResult(
                false,
                RequiredSmapiFiles,
                Array.Empty<string>(),
                "SMAPI 核心目录不存在，需要重新安装 SMAPI。",
                RuntimeCheckCategory.DirectoryMissing,
                "请前往「工具箱 → SMAPI 引擎中心」重新安装 SMAPI 核心包。",
                Integrity: IntegrityStatus.Missing
            );
        }

        try
        {
            _ = Directory.GetFiles(smapiDirPath);
        }
        catch (UnauthorizedAccessException)
        {
            return new RuntimeValidationResult(
                false,
                Array.Empty<string>(),
                Array.Empty<string>(),
                "无法访问 SMAPI 核心目录（权限不足）。",
                RuntimeCheckCategory.PermissionDenied,
                "请检查应用存储权限或重新授权后重试。",
                Integrity: IntegrityStatus.PermissionDenied
            );
        }

        var missing = new List<string>();
        var corrupted = new List<string>();
        var hashes = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        var category = RuntimeCheckCategory.Ok;
        int trustedMatchedCount = 0;

        foreach (string relName in RequiredSmapiFiles)
        {
            string fullPath = Path.Combine(smapiDirPath, relName);
            if (!File.Exists(fullPath))
            {
                missing.Add(relName);
                category = RuntimeCheckCategory.FileMissing;
                continue;
            }

            var info = new FileInfo(fullPath);
            string? peReason = null;
            if (info.Length < 1024 || !IsValidManagedPeClrAssembly(fullPath, out peReason))
            {
                corrupted.Add($"{relName} ({peReason ?? $"size={info.Length}B"})");
                if (category == RuntimeCheckCategory.Ok) category = RuntimeCheckCategory.FileCorrupted;
                continue;
            }

            string sha = ComputeSha256Hex(fullPath);
            hashes[relName] = sha;

            if (trustedSha256 is not null &&
                trustedSha256.TryGetValue(relName, out string? expected) &&
                !string.IsNullOrWhiteSpace(expected))
            {
                if (!string.Equals(sha, expected.Trim(), StringComparison.OrdinalIgnoreCase))
                {
                    corrupted.Add($"{relName} (SHA-256 mismatch)");
                    category = RuntimeCheckCategory.ChecksumMismatch;
                }
                else
                {
                    trustedMatchedCount++;
                }
            }
        }

        bool valid = missing.Count == 0 && corrupted.Count == 0;
        bool allHashesTrustedVerified = valid && trustedMatchedCount == RequiredSmapiFiles.Length;
        var integrity = !valid
            ? (category switch
            {
                RuntimeCheckCategory.FileMissing => IntegrityStatus.Missing,
                RuntimeCheckCategory.ChecksumMismatch => IntegrityStatus.ChecksumMismatch,
                _ => IntegrityStatus.Corrupted
            })
            : (allHashesTrustedVerified
                ? IntegrityStatus.VerifiedWithTrustedHash
                : IntegrityStatus.UnverifiedNoTrustedHash);

        string summary = !valid
            ? $"SMAPI 核心校验失败：缺失 {missing.Count} 项，异常 {corrupted.Count} 项"
            : allHashesTrustedVerified
                ? "SMAPI 核心文件完整（PE/CLR 结构与可信 SHA-256 校验通过）"
                : "SMAPI 核心 PE/CLR 结构正常（未提供可信基线哈希，完整性未认证）";
        string? hint = valid ? null : "请在「SMAPI 引擎中心」卸载并重新安装对应版本的 SMAPI 核心。";

        return new RuntimeValidationResult(valid, missing, corrupted, summary, category, hint, hashes, integrity);
    }

    public RuntimeValidationResult ValidateNativeLibrary(
        string? nativeLibDir,
        string libName = "libmonosgen-2.0.so",
        string? trustedSha256 = null)
    {
        if (string.IsNullOrWhiteSpace(nativeLibDir) || !Directory.Exists(nativeLibDir))
        {
            return new RuntimeValidationResult(
                false,
                new[] { libName },
                Array.Empty<string>(),
                $"原生库目录不存在：{nativeLibDir ?? "(空)"}",
                RuntimeCheckCategory.DirectoryMissing,
                "请重新安装 Junimo Box ARM64 安装包。",
                Integrity: IntegrityStatus.Missing
            );
        }

        string path = Path.Combine(nativeLibDir, libName);
        if (!File.Exists(path))
        {
            return new RuntimeValidationResult(
                false,
                new[] { libName },
                Array.Empty<string>(),
                $"缺少关键运行库 {libName}",
                RuntimeCheckCategory.FileMissing,
                "当前安装包不完整，请下载官方 arm64-v8a APK 重新安装。",
                Integrity: IntegrityStatus.Missing
            );
        }

        var info = new FileInfo(path);
        if (info.Length < 100_000)
        {
            return new RuntimeValidationResult(
                false,
                Array.Empty<string>(),
                new[] { $"{libName} (size={info.Length}B)" },
                $"运行库 {libName} 体积异常，可能已损坏",
                RuntimeCheckCategory.FileCorrupted,
                "请重新安装 Junimo Box APK 修复原生运行库。",
                Integrity: IntegrityStatus.Corrupted
            );
        }

        if (!IsArm64ElfBinary(path))
        {
            return new RuntimeValidationResult(
                false,
                Array.Empty<string>(),
                new[] { $"{libName} (not ARM64 ELF)" },
                $"运行库 {libName} 架构不匹配（需要 arm64-v8a ELF64）",
                RuntimeCheckCategory.ArchitectureMismatch,
                "请确认设备为 ARM64 架构并安装 arm64-v8a 版本 APK。",
                Integrity: IntegrityStatus.ArchitectureMismatch
            );
        }

        string sha = ComputeSha256Hex(path);
        var hashes = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase) { [libName] = sha };

        if (!string.IsNullOrWhiteSpace(trustedSha256))
        {
            if (!string.Equals(sha, trustedSha256.Trim(), StringComparison.OrdinalIgnoreCase))
            {
                return new RuntimeValidationResult(
                    false,
                    Array.Empty<string>(),
                    new[] { $"{libName} (SHA-256 mismatch)" },
                    $"运行库 {libName} SHA-256 校验不匹配",
                    RuntimeCheckCategory.ChecksumMismatch,
                    "安装包可能已被篡改或损坏，请重新下载官方发布包。",
                    hashes,
                    IntegrityStatus.ChecksumMismatch
                );
            }

            return new RuntimeValidationResult(
                true,
                Array.Empty<string>(),
                Array.Empty<string>(),
                $"运行库 {libName} 正常（ARM64 ELF + 可信 SHA-256 已验证）",
                RuntimeCheckCategory.Ok,
                null,
                hashes,
                IntegrityStatus.VerifiedWithTrustedHash
            );
        }

        return new RuntimeValidationResult(
            true,
            Array.Empty<string>(),
            Array.Empty<string>(),
            $"运行库 {libName} ARM64 ELF 结构正常（未提供可信基线哈希，完整性未认证）",
            RuntimeCheckCategory.Ok,
            null,
            hashes,
            IntegrityStatus.UnverifiedNoTrustedHash
        );
    }

    /// <summary>
    /// Validates DOS MZ header, PE\0\0 signature, COFF Machine, Optional Header magic (PE32/PE32+),
    /// and non-zero CLR Runtime Header DataDirectory[14] (IMAGE_COR20_HEADER >= 72 bytes).
    /// </summary>
    public static bool IsValidManagedPeClrAssembly(string filePath, out string? failureReason)
    {
        try
        {
            using var fs = File.OpenRead(filePath);
            if (fs.Length < 256)
            {
                failureReason = "file too small for PE/CLR";
                return false;
            }

            using var br = new BinaryReader(fs);
            ushort mz = br.ReadUInt16();
            if (mz != 0x5A4D) // "MZ" little-endian
            {
                failureReason = "missing MZ header";
                return false;
            }

            fs.Seek(0x3C, SeekOrigin.Begin);
            int peOffset = br.ReadInt32();
            if (peOffset < 0x40 || peOffset + 256 > fs.Length)
            {
                failureReason = "invalid PE header offset";
                return false;
            }

            fs.Seek(peOffset, SeekOrigin.Begin);
            uint peSig = br.ReadUInt32();
            if (peSig != 0x00004550) // "PE\0\0"
            {
                failureReason = "missing PE signature";
                return false;
            }

            ushort machine = br.ReadUInt16();
            bool validMachine = machine is 0x014C or 0x8664 or 0xAA64; // I386(AnyCPU), AMD64, ARM64
            if (!validMachine)
            {
                failureReason = $"unsupported PE machine 0x{machine:X4}";
                return false;
            }

            // Skip remaining COFF header fields (18 bytes after Machine) to Optional Header
            fs.Seek(peOffset + 24, SeekOrigin.Begin);
            ushort optMagic = br.ReadUInt16();
            int clrDirOffset;
            if (optMagic == 0x010B) // PE32
            {
                clrDirOffset = peOffset + 24 + 96 + (14 * 8);
            }
            else if (optMagic == 0x020B) // PE32+
            {
                clrDirOffset = peOffset + 24 + 112 + (14 * 8);
            }
            else
            {
                failureReason = $"invalid PE optional header magic 0x{optMagic:X4}";
                return false;
            }

            if (clrDirOffset + 8 > fs.Length)
            {
                failureReason = "truncated PE optional header";
                return false;
            }

            fs.Seek(clrDirOffset, SeekOrigin.Begin);
            uint clrRva = br.ReadUInt32();
            uint clrSize = br.ReadUInt32();
            if (clrRva == 0 || clrSize < 72)
            {
                failureReason = "missing CLR runtime header";
                return false;
            }

            failureReason = null;
            return true;
        }
        catch (Exception ex)
        {
            failureReason = ex.Message;
            return false;
        }
    }

    private static bool IsArm64ElfBinary(string filePath)
    {
        Span<byte> header = stackalloc byte[20];
        using var fs = File.OpenRead(filePath);
        if (fs.Read(header) < 20) return false;
        bool magic = header[0] == 0x7F && header[1] == (byte)'E' && header[2] == (byte)'L' && header[3] == (byte)'F';
        bool elf64 = header[4] == 2;
        ushort eMachine = (ushort)(header[18] | (header[19] << 8));
        return magic && elf64 && eMachine == 183;
    }
}
