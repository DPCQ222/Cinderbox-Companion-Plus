#nullable enable
using System;
using System.Text.RegularExpressions;

namespace Launcher.Engine;

/// <summary>
/// Immutable semantic version value object for Stardew Valley, SMAPI, and runtime compatibility checks.
/// Pure .NET (no Android dependency) so it can be unit-tested on any host.
/// </summary>
public readonly struct EngineVersion : IComparable<EngineVersion>, IEquatable<EngineVersion>
{
    private static readonly Regex VersionRegex = new(
        @"^\s*v?(?<major>\d+)\.(?<minor>\d+)(?:\.(?<patch>\d+))?(?:\.(?<revision>\d+))?(?:-(?<pre>[0-9A-Za-z.\-]+))?\s*$",
        RegexOptions.Compiled
    );

    public int Major { get; }
    public int Minor { get; }
    public int Patch { get; }
    public int Revision { get; }
    public string? Prerelease { get; }

    public EngineVersion(int major, int minor, int patch = 0, int revision = 0, string? prerelease = null)
    {
        if (major < 0 || minor < 0 || patch < 0 || revision < 0)
            throw new ArgumentOutOfRangeException(nameof(major), "Version components must be non-negative.");

        Major = major;
        Minor = minor;
        Patch = patch;
        Revision = revision;
        Prerelease = string.IsNullOrWhiteSpace(prerelease) ? null : prerelease.Trim();
    }

    public static bool TryParse(string? raw, out EngineVersion version)
    {
        version = default;
        if (string.IsNullOrWhiteSpace(raw))
            return false;

        var m = VersionRegex.Match(raw);
        if (!m.Success)
            return false;

        if (!int.TryParse(m.Groups["major"].Value, out int major)) return false;
        if (!int.TryParse(m.Groups["minor"].Value, out int minor)) return false;
        int patch = m.Groups["patch"].Success && int.TryParse(m.Groups["patch"].Value, out int p) ? p : 0;
        int rev = m.Groups["revision"].Success && int.TryParse(m.Groups["revision"].Value, out int r) ? r : 0;
        string? pre = m.Groups["pre"].Success ? m.Groups["pre"].Value : null;

        version = new EngineVersion(major, minor, patch, rev, pre);
        return true;
    }

    public int CompareTo(EngineVersion other)
    {
        int c = Major.CompareTo(other.Major);
        if (c != 0) return c;
        c = Minor.CompareTo(other.Minor);
        if (c != 0) return c;
        c = Patch.CompareTo(other.Patch);
        if (c != 0) return c;
        c = Revision.CompareTo(other.Revision);
        if (c != 0) return c;

        // Release version > prerelease of same numeric tuple
        if (Prerelease is null && other.Prerelease is not null) return 1;
        if (Prerelease is not null && other.Prerelease is null) return -1;
        if (Prerelease is null && other.Prerelease is null) return 0;
        return string.CompareOrdinal(Prerelease, other.Prerelease);
    }

    public bool Equals(EngineVersion other) => CompareTo(other) == 0;
    public override bool Equals(object? obj) => obj is EngineVersion other && Equals(other);
    public override int GetHashCode() => HashCode.Combine(Major, Minor, Patch, Revision, Prerelease);

    public static bool operator <(EngineVersion a, EngineVersion b) => a.CompareTo(b) < 0;
    public static bool operator >(EngineVersion a, EngineVersion b) => a.CompareTo(b) > 0;
    public static bool operator <=(EngineVersion a, EngineVersion b) => a.CompareTo(b) <= 0;
    public static bool operator >=(EngineVersion a, EngineVersion b) => a.CompareTo(b) >= 0;
    public static bool operator ==(EngineVersion a, EngineVersion b) => a.Equals(b);
    public static bool operator !=(EngineVersion a, EngineVersion b) => !a.Equals(b);

    public override string ToString()
    {
        string core = Revision > 0 ? $"{Major}.{Minor}.{Patch}.{Revision}" : $"{Major}.{Minor}.{Patch}";
        return Prerelease is null ? core : $"{core}-{Prerelease}";
    }
}
