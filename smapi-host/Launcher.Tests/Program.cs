#nullable enable
using System;
using System.Collections.Generic;
using System.IO;
using System.Reflection;
using System.Threading;
using Launcher.Engine;

namespace Launcher.Tests;

[AttributeUsage(AttributeTargets.Method)]
internal sealed class TestCaseAttribute : Attribute { }

internal static class Assert
{
    public static void True(bool condition, string message = "Expected true")
    {
        if (!condition) throw new Exception(message);
    }

    public static void False(bool condition, string message = "Expected false")
    {
        if (condition) throw new Exception(message);
    }

    public static void Equal<T>(T expected, T actual, string? message = null)
    {
        if (!Equals(expected, actual))
            throw new Exception(message ?? $"Expected '{expected}', got '{actual}'");
    }
}

internal static class EngineTests
{
    private static byte[] MakeFakePeClr(bool includePeSig = true, bool includeClrHeader = true, ushort machine = 0x014C, int size = 2048)
    {
        var data = new byte[size];
        data[0] = 0x4D; // 'M'
        data[1] = 0x5A; // 'Z'
        int peOffset = 0x80;
        BitConverter.GetBytes(peOffset).CopyTo(data, 0x3C);
        if (includePeSig)
        {
            data[peOffset] = (byte)'P';
            data[peOffset + 1] = (byte)'E';
            data[peOffset + 2] = 0;
            data[peOffset + 3] = 0;
            BitConverter.GetBytes(machine).CopyTo(data, peOffset + 4);
            // PE32 optional header magic = 0x010B at peOffset + 24
            BitConverter.GetBytes((ushort)0x010B).CopyTo(data, peOffset + 24);
            if (includeClrHeader)
            {
                int clrDirOffset = peOffset + 24 + 96 + (14 * 8);
                BitConverter.GetBytes((uint)0x2008).CopyTo(data, clrDirOffset);     // CLR RVA
                BitConverter.GetBytes((uint)72).CopyTo(data, clrDirOffset + 4);     // CLR Size
            }
        }
        return data;
    }

    private static byte[] MakeFakeElf(ushort eMachine, int size = 120_000)
    {
        var data = new byte[size];
        data[0] = 0x7F;
        data[1] = (byte)'E';
        data[2] = (byte)'L';
        data[3] = (byte)'F';
        data[4] = 2; // ELF64
        data[18] = (byte)(eMachine & 0xFF);
        data[19] = (byte)((eMachine >> 8) & 0xFF);
        return data;
    }

    [TestCase]
    public static void EngineVersion_ParsesAndComparesSemVerAndFourPartVersions()
    {
        Assert.True(EngineVersion.TryParse("1.6.15.2", out var v16152));
        Assert.True(EngineVersion.TryParse("v1.6.15.3", out var v16153));
        Assert.True(EngineVersion.TryParse("4.1.10-beta.1", out var vBeta));
        Assert.True(EngineVersion.TryParse("4.1.10", out var vRel));

        Assert.True(v16152 < v16153, "1.6.15.2 should be < 1.6.15.3");
        Assert.True(vBeta < vRel, "Prerelease should sort before release");
        Assert.False(EngineVersion.TryParse("not-a-version", out _));
        Assert.Equal("1.6.15.2", v16152.ToString());
        Assert.Equal("4.1.10-beta.1", vBeta.ToString());
    }

    [TestCase]
    public static void CompatibilityChecker_ReportsSpecificFailureReasons()
    {
        var checker = new GameCompatibilityChecker();

        var missingGame = checker.Evaluate(false, null, true, "4.1.10");
        Assert.False(missingGame.IsCompatible);
        Assert.Equal(CompatibilityCode.GameNotInstalled, missingGame.Code);

        var oldGame = checker.Evaluate(true, "1.5.6.39", true, "4.1.10");
        Assert.False(oldGame.IsCompatible);
        Assert.Equal(CompatibilityCode.GameVersionTooOld, oldGame.Code);

        var missingSmapi = checker.Evaluate(true, "1.6.15.3", false, null);
        Assert.False(missingSmapi.IsCompatible);
        Assert.Equal(CompatibilityCode.SmapiNotInstalled, missingSmapi.Code);

        var oldSmapi = checker.Evaluate(true, "1.6.15.3", true, "3.18.6");
        Assert.False(oldSmapi.IsCompatible);
        Assert.Equal(CompatibilityCode.SmapiVersionTooOld, oldSmapi.Code);

        var ok = checker.Evaluate(true, "1.6.15.3", true, "4.1.10");
        Assert.True(ok.IsCompatible);
        Assert.Equal(CompatibilityCode.Ok, ok.Code);
    }

    [TestCase]
    public static void RuntimeValidator_ValidatesPeClrHeadersArm64ElfAndHonestSha256()
    {
        var validator = new RuntimeValidator();
        string tempDir = Path.Combine(Path.GetTempPath(), "junimo-rt-test-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(tempDir);
        try
        {
            var missingRes = validator.ValidateSmapiDirectory(tempDir);
            Assert.False(missingRes.IsValid);
            Assert.Equal(RuntimeCheckCategory.FileMissing, missingRes.Category);

            // File with ONLY MZ header (no PE signature) MUST be rejected!
            File.WriteAllBytes(Path.Combine(tempDir, "StardewModdingAPI.dll"), MakeFakePeClr());
            File.WriteAllBytes(Path.Combine(tempDir, "StardewModdingAPI.Toolkit.dll"), MakeFakePeClr());
            File.WriteAllBytes(Path.Combine(tempDir, "StardewModdingAPI.Toolkit.CoreInterfaces.dll"), MakeFakePeClr(includePeSig: false));
            var onlyMz = validator.ValidateSmapiDirectory(tempDir);
            Assert.False(onlyMz.IsValid);
            Assert.Equal(RuntimeCheckCategory.FileCorrupted, onlyMz.Category);

            // File with PE signature but NO CLR header MUST be rejected!
            File.WriteAllBytes(Path.Combine(tempDir, "StardewModdingAPI.Toolkit.CoreInterfaces.dll"), MakeFakePeClr(includeClrHeader: false));
            var noClr = validator.ValidateSmapiDirectory(tempDir);
            Assert.False(noClr.IsValid);
            Assert.Equal(RuntimeCheckCategory.FileCorrupted, noClr.Category);

            // Valid PE+CLR headers WITHOUT trusted SHA-256 -> passes structure check, honestly marked UnverifiedNoTrustedHash
            File.WriteAllBytes(Path.Combine(tempDir, "StardewModdingAPI.Toolkit.CoreInterfaces.dll"), MakeFakePeClr());
            var unverifiedRes = validator.ValidateSmapiDirectory(tempDir);
            Assert.True(unverifiedRes.IsValid);
            Assert.Equal(IntegrityStatus.UnverifiedNoTrustedHash, unverifiedRes.Integrity);

            // Valid PE+CLR headers WITH matching trusted SHA-256 -> VerifiedWithTrustedHash
            var trustedMap = new Dictionary<string, string>(unverifiedRes.ComputedSha256!);
            var verifiedRes = validator.ValidateSmapiDirectory(tempDir, trustedMap);
            Assert.True(verifiedRes.IsValid);
            Assert.Equal(IntegrityStatus.VerifiedWithTrustedHash, verifiedRes.Integrity);

            // Wrong expected SHA-256 fails with ChecksumMismatch
            var badSha = validator.ValidateSmapiDirectory(
                tempDir,
                new Dictionary<string, string> { ["StardewModdingAPI.dll"] = "DEADBEEF" }
            );
            Assert.False(badSha.IsValid);
            Assert.Equal(RuntimeCheckCategory.ChecksumMismatch, badSha.Category);
            Assert.Equal(IntegrityStatus.ChecksumMismatch, badSha.Integrity);

            // x86_64 ELF (e_machine=62) must fail ArchitectureMismatch
            string soPath = Path.Combine(tempDir, "libmonosgen-2.0.so");
            File.WriteAllBytes(soPath, MakeFakeElf(eMachine: 62));
            var wrongArch = validator.ValidateNativeLibrary(tempDir);
            Assert.False(wrongArch.IsValid);
            Assert.Equal(RuntimeCheckCategory.ArchitectureMismatch, wrongArch.Category);

            // ARM64 ELF without trusted hash -> UnverifiedNoTrustedHash; with trusted hash -> VerifiedWithTrustedHash
            File.WriteAllBytes(soPath, MakeFakeElf(eMachine: 183));
            var okNativeNoHash = validator.ValidateNativeLibrary(tempDir);
            Assert.True(okNativeNoHash.IsValid);
            Assert.Equal(IntegrityStatus.UnverifiedNoTrustedHash, okNativeNoHash.Integrity);

            string actualSoSha = RuntimeValidator.ComputeSha256Hex(soPath);
            var okNativeVerified = validator.ValidateNativeLibrary(tempDir, trustedSha256: actualSoSha);
            Assert.True(okNativeVerified.IsValid);
            Assert.Equal(IntegrityStatus.VerifiedWithTrustedHash, okNativeVerified.Integrity);
        }
        finally
        {
            Directory.Delete(tempDir, recursive: true);
        }
    }

    [TestCase]
    public static void LifecycleStateMachine_EnforcesSessionIsolationAndLegalTransitions()
    {
        long fakeNow = 1_000L;
        var fsm = new GameLifecycleStateMachine(clockMs: () => fakeNow, startupTimeoutMs: 10_000L, recoveryTimeoutMs: 5_000L);

        // Illegal transition from Stopped -> Running must be rejected
        var illegal = fsm.ApplySessionEvent("any", GameProcessState.Running, pid: 100);
        Assert.False(illegal.Accepted);
        Assert.Equal(GameProcessState.Stopped, fsm.Snapshot.State);

        // Launch Session 1
        Assert.True(fsm.TryBeginLaunch(out string? session1, out _));
        Assert.True(!string.IsNullOrEmpty(session1));
        Assert.Equal(GameProcessState.Preparing, fsm.Snapshot.State);

        // Duplicate launch blocked
        Assert.False(fsm.TryBeginLaunch(out _, out _));

        // Normal start -> running -> stopping -> stopped
        Assert.True(fsm.ApplySessionEvent(session1, GameProcessState.Starting, pid: 1111).Accepted);
        Assert.True(fsm.ApplySessionEvent(session1, GameProcessState.Running, pid: 1111).Accepted);
        Assert.True(fsm.ApplySessionEvent(session1, GameProcessState.Stopping).Accepted);
        // Duplicate stop ignored cleanly
        Assert.False(fsm.ApplySessionEvent(session1, GameProcessState.Stopping).Accepted);
        Assert.True(fsm.ApplySessionEvent(session1, GameProcessState.Stopped).Accepted);

        // Launch Session 2
        Assert.True(fsm.TryBeginLaunch(out string? session2, out _));
        Assert.True(session1 != session2);
        Assert.True(fsm.ApplySessionEvent(session2, GameProcessState.Starting, pid: 2222).Accepted);
        Assert.True(fsm.ApplySessionEvent(session2, GameProcessState.Running, pid: 2222).Accepted);

        // Stale delayed Stopped/Crashed event from Session 1 MUST NOT overwrite Session 2!
        var staleStop = fsm.ApplySessionEvent(session1, GameProcessState.Stopped);
        Assert.False(staleStop.Accepted);
        Assert.Equal(GameProcessState.Running, fsm.Snapshot.State);
        Assert.Equal(2222, fsm.Snapshot.GamePid);

        // Null / empty SessionId MUST be rejected while Session 2 is active
        Assert.False(fsm.ApplySessionEvent(null, GameProcessState.Stopped).Accepted);
        Assert.False(fsm.ApplySessionEvent("", GameProcessState.Crashed, error: "bogus").Accepted);
        Assert.False(fsm.ApplySessionEvent("   ", GameProcessState.Stopping).Accepted);

        // Correct SessionId but wrong PID MUST be rejected
        Assert.False(fsm.ApplySessionEvent(session2, GameProcessState.Stopping, pid: 9999).Accepted);
        Assert.Equal(GameProcessState.Running, fsm.Snapshot.State);

        // Unexpected process death detected by health probe
        Assert.True(fsm.CheckProcessHealth(pid => pid != 2222));
        Assert.Equal(GameProcessState.Crashed, fsm.Snapshot.State);

        // Recovery flow -> Starting allowed, and recovery timeout detected
        Assert.True(fsm.ApplySessionEvent(session2, GameProcessState.Recovering).Accepted);
        fakeNow += 6_000L;
        Assert.True(fsm.EvaluateTimeout());
        Assert.Equal(GameProcessState.Crashed, fsm.Snapshot.State);
    }

    [TestCase]
    public static void LifecycleMonitor_AutomaticallyDetectsTimeoutAndProcessDeath()
    {
        long fakeNow = 1_000L;
        var fsm = new GameLifecycleStateMachine(clockMs: () => fakeNow, startupTimeoutMs: 500L);
        Assert.True(fsm.TryBeginLaunch(out string? s1, out _));
        Assert.True(fsm.ApplySessionEvent(s1, GameProcessState.Starting, pid: 9999).Accepted);

        bool pidAlive = true;
        using var monitor = new GameLifecycleMonitor(fsm, isPidAlive: _ => pidAlive, pollIntervalMs: 40);

        // Advance virtual clock past startup timeout; monitor should auto-transition without manual EvaluateTimeout()
        fakeNow += 1_000L;
        Thread.Sleep(150);
        Assert.Equal(GameProcessState.Crashed, fsm.Snapshot.State);

        // Start a new session, move to Running, then simulate unexpected PID exit
        Assert.True(fsm.TryBeginLaunch(out string? s2, out _));
        Assert.True(fsm.ApplySessionEvent(s2, GameProcessState.Starting, pid: 8888).Accepted);
        Assert.True(fsm.ApplySessionEvent(s2, GameProcessState.Running, pid: 8888).Accepted);
        pidAlive = false;
        Thread.Sleep(150);
        Assert.Equal(GameProcessState.Crashed, fsm.Snapshot.State);
    }
}

internal static class Program
{
    public static int Main()
    {
        int passed = 0;
        int failed = 0;

        foreach (var method in typeof(EngineTests).GetMethods(BindingFlags.Public | BindingFlags.Static))
        {
            if (method.GetCustomAttribute<TestCaseAttribute>() is null) continue;
            try
            {
                method.Invoke(null, null);
                Console.WriteLine($"[PASS] {method.Name}");
                passed++;
            }
            catch (TargetInvocationException ex)
            {
                Console.Error.WriteLine($"[FAIL] {method.Name}: {ex.InnerException?.Message ?? ex.Message}");
                failed++;
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine($"[FAIL] {method.Name}: {ex.Message}");
                failed++;
            }
        }

        Console.WriteLine($"C# Engine Tests: {passed} passed, {failed} failed.");
        return failed == 0 ? 0 : 1;
    }
}
