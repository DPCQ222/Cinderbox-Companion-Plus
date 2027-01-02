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

public sealed record RuntimeValidationResult(
    bool IsValid,
    IReadOnlyList<string> MissingFiles,
    IReadOnlyList<string> CorruptedFiles,
    string Summary,
    RuntimeCheckCategory Category = RuntimeCheckCategory.Ok,
    string? RepairHint = null,
    IReadOnlyDictionary<string, string>? VerifiedSha256 = null
);

/// <summary>
/// Validates critical SMAPI / game runtime directories, ELF ARM64 native libraries,
/// PE/MZ managed assemblies, directory accessibility, and optional SHA-256 digests.
/// Pure .NET so every check is unit-testable offline.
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
        IReadOnlyDictionary<string, string>? expectedSha256 = null)
    {
        if (string.IsNullOrWhiteSpace(smapiDirPath) || !Directory.Exists(smapiDirPath))
        {
            return new RuntimeValidationResult(
                false,
                RequiredSmapiFiles,
                Array.Empty<string>(),
                "SMAPI 核心目录不存在，需要重新安装 SMAPI。",
                RuntimeCheckCategory.DirectoryMissing,
                "请前往「工具箱 → SMAPI 引擎中心」重新安装 SMAPI 核心包。"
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
                "请检查应用存储权限或重新授权后重试。"
            );
        }

        var missing = new List<string>();
        var corrupted = new List<string>();
        var hashes = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        var category = RuntimeCheckCategory.Ok;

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
            if (info.Length < 1024 || !HasPeMzHeader(fullPath))
            {
                corrupted.Add($"{relName} (size={info.Length}B, invalid PE header)");
                if (category == RuntimeCheckCategory.Ok) category = RuntimeCheckCategory.FileCorrupted;
                continue;
            }

            string sha = ComputeSha256Hex(fullPath);
            hashes[relName] = sha;

            if (expectedSha256 is not null &&
                expectedSha256.TryGetValue(relName, out string? expected) &&
                !string.IsNullOrWhiteSpace(expected) &&
                !string.Equals(sha, expected.Trim(), StringComparison.OrdinalIgnoreCase))
            {
                corrupted.Add($"{relName} (SHA-256 mismatch)");
                category = RuntimeCheckCategory.ChecksumMismatch;
            }
        }

        bool valid = missing.Count == 0 && corrupted.Count == 0;
        string summary = valid
            ? "SMAPI 核心文件完整（PE 头与 SHA-256 校验通过）"
            : $"SMAPI 核心校验失败：缺失 {missing.Count} 项，异常 {corrupted.Count} 项";
        string? hint = valid ? null : "请在「SMAPI 引擎中心」卸载并重新安装对应版本的 SMAPI 核心。";

        return new RuntimeValidationResult(valid, missing, corrupted, summary, category, hint, hashes);
    }

    public RuntimeValidationResult ValidateNativeLibrary(
        string? nativeLibDir,
        string libName = "libmonosgen-2.0.so",
        string? expectedSha256 = null)
    {
        if (string.IsNullOrWhiteSpace(nativeLibDir) || !Directory.Exists(nativeLibDir))
        {
            return new RuntimeValidationResult(
                false,
                new[] { libName },
                Array.Empty<string>(),
                $"原生库目录不存在：{nativeLibDir ?? "(空)"}",
                RuntimeCheckCategory.DirectoryMissing,
                "请重新安装 Junimo Box ARM64 安装包。"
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
                "当前安装包不完整，请下载官方 arm64-v8a APK 重新安装。"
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
                "请重新安装 Junimo Box APK 修复原生运行库。"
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
                "请确认设备为 ARM64 架构并安装 arm64-v8a 版本 APK。"
            );
        }

        string sha = ComputeSha256Hex(path);
        var hashes = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase) { [libName] = sha };

        if (!string.IsNullOrWhiteSpace(expectedSha256) &&
            !string.Equals(sha, expectedSha256.Trim(), StringComparison.OrdinalIgnoreCase))
        {
            return new RuntimeValidationResult(
                false,
                Array.Empty<string>(),
                new[] { $"{libName} (SHA-256 mismatch)" },
                $"运行库 {libName} SHA-256 校验不匹配",
                RuntimeCheckCategory.ChecksumMismatch,
                "安装包可能已被篡改或损坏，请重新下载官方发布包。",
                hashes
            );
        }

        return new RuntimeValidationResult(
            true,
            Array.Empty<string>(),
            Array.Empty<string>(),
            $"运行库 {libName} 正常（ARM64 ELF + SHA-256 已校验）",
            RuntimeCheckCategory.Ok,
            null,
            hashes
        );
    }

    private static bool HasPeMzHeader(string filePath)
    {
        Span<byte> header = stackalloc byte[2];
        using var fs = File.OpenRead(filePath);
        return fs.Read(header) == 2 && header[0] == 0x4D && header[1] == 0x5A; // 'M', 'Z'
    }

    private static bool IsArm64ElfBinary(string filePath)
    {
        // ELF magic (0x7F 'E' 'L' 'F'), EI_CLASS == 2 (64-bit), e_machine at offset 18 == 183 (EM_AARCH64 LE)
        Span<byte> header = stackalloc byte[20];
        using var fs = File.OpenRead(filePath);
        if (fs.Read(header) < 20) return false;
        bool magic = header[0] == 0x7F && header[1] == (byte)'E' && header[2] == (byte)'L' && header[3] == (byte)'F';
        bool elf64 = header[4] == 2;
        ushort eMachine = (ushort)(header[18] | (header[19] << 8));
        return magic && elf64 && eMachine == 183;
    }
}
