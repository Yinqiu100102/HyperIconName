/*
 * HyperIconName desktop runtime-title patch for HyperOS 4 (com.miui.home).
 *
 * The launcher's Flutter/Rust code syncs a cloned app shortcut's title from the
 * MAIN user's app label (getActivityInfo with userId 0) during warmUpDualAppIcon.
 * That unconditionally overwrites the clone's custom title with the main app's
 * label, even though the clone shortcut itself carries userHandle 999.
 *
 * This library runs inside the launcher process (injected by LSPosed native_init)
 * and patches the launcher at runtime:
 *   - Dart's _resolveActivityLabel in libapp.so, so clone users 991..999 take
 *     the LauncherApps(actual user) path instead of the owner/main label path
 *     (this stops warmUpDualAppIcon from overwriting the clone title with the
 *     main app's name);
 *   - the Activity label bridge and the item serializer in libapp_launcher.so,
 *     so clone DTOs carry the configured name and the system label hooks are
 *     consulted with the clone user.
 * Name replacement only applies to users 991..999 with an entry in
 * iconname-clone-names.tsv. Without a map the hooks are pass-through, but the
 * Dart label patch is still installed so clones resolve their own labels.
 * If the launcher is an unknown build (instruction patterns do not match),
 * nothing is patched.
 *
 * The ELF reading and AArch64 instruction patterns are adapted from
 * MiAppXSpace-Magisk (MIT, L0NE-6 / isxlan0): runtime_scan.cpp, native_scan.h,
 * runtime_titles.cpp and NativePatterns.java. Patterns are matched at runtime;
 * no hard-coded function addresses are used.
 */
#include <android/log.h>
#include <elf.h>
#include <fcntl.h>
#include <pthread.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <sys/sysmacros.h>
#include <sys/uio.h>
#include <unistd.h>

#include <atomic>
#include <algorithm>
#include <chrono>
#include <ctime>
#include <cstdarg>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <memory>
#include <map>
#include <mutex>
#include <set>
#include <stdexcept>
#include <string>
#include <thread>
#include <unordered_map>
#include <vector>

#include "titles_patterns.h"

#define LOG_TAG "IconNameTitles"
#define TITLES_LOG_PATH "/data/user_de/0/com.miui.home/files/iconname_titles_native.log"
#define TITLES_TSV_PATH "/data/user_de/0/com.miui.home/files/iconname-clone-names.tsv"
#define TITLES_ICONS_TSV_PATH "/data/user_de/0/com.miui.home/files/iconname-clone-icons.tsv"

static pthread_mutex_t g_log_lock = PTHREAD_MUTEX_INITIALIZER;

static void titles_log(const char *fmt, ...) {
    char msg[512];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(msg, sizeof(msg), fmt, ap);
    va_end(ap);
    __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "%s", msg);
    pthread_mutex_lock(&g_log_lock);
    FILE *f = fopen(TITLES_LOG_PATH, "a");
    if (f) {
        time_t now = time(NULL);
        struct tm tmv;
        localtime_r(&now, &tmv);
        char ts[32];
        strftime(ts, sizeof(ts), "%Y-%m-%d %H:%M:%S", &tmv);
        fprintf(f, "%s [%d] %s\n", ts, (int) getpid(), msg);
        fclose(f);
        chmod(TITLES_LOG_PATH, 0644);
    }
    pthread_mutex_unlock(&g_log_lock);
}

// ------------------------------------------------------------------ ELF reader
namespace {

using ByteVec = std::vector<uint8_t>;

inline void require(bool ok, const char *why) {
    if (!ok) throw std::runtime_error(why);
}
inline void require(bool ok, const std::string &why) {
    if (!ok) throw std::runtime_error(why);
}

struct Pattern {
    const uint32_t *data;
    size_t size;
};

template <size_t N>
constexpr Pattern pattern(const uint32_t (&data)[N]) {
    return {data, N};
}

inline uint32_t mask(uint32_t op, int index, int length) {
    if ((op & 0x7c000000) == 0x14000000) {
        int target = index + (static_cast<int32_t>(op << 6) >> 6);
        return target >= 0 && target < length ? ~0U : 0xfc000000U;
    }
    if ((op & 0x1f000000) == 0x10000000) return 0x9f00001f;
    if ((op & 0x3b000000) == 0x18000000) return 0xff00001f;
    return ~0U;
}

struct Mapping {
    uintptr_t start, end;
    uint64_t offset, inode;
    unsigned major, minor;
    bool executable;
    std::string path;
};

std::vector<Mapping> mappings_from(const char *source = "/proc/self/maps") {
    std::vector<Mapping> result;
    FILE *file = std::fopen(source, "r");
    if (!file) return result;
    char line[8192];
    while (std::fgets(line, sizeof(line), file)) {
        Mapping m{};
        char permissions[5];
        int at = 0;
        if (std::sscanf(line, "%lx-%lx %4s %lx %x:%x %lu %n", &m.start, &m.end, permissions,
                        &m.offset, &m.major, &m.minor, &m.inode, &at) != 7 ||
            permissions[0] != 'r') {
            continue;
        }
        m.path = line + at;
        while (!m.path.empty() && (m.path.back() == '\n' || m.path.back() == '\r')) m.path.pop_back();
        m.executable = permissions[2] == 'x';
        result.push_back(std::move(m));
    }
    std::fclose(file);
    return result;
}

// Never dereference a library mapping directly: a mapping can disappear while
// the launcher is being reloaded (for example right after a module update).
// process_vm_readv reports an error instead of crashing the launcher.
bool safe_read_memory(uintptr_t address, void *out, size_t size) {
    if (!address || !out || !size) return false;
    struct iovec local{out, size};
    struct iovec remote{reinterpret_cast<void *>(address), size};
    ssize_t read = process_vm_readv(getpid(), &local, 1, &remote, 1, 0);
    return read == static_cast<ssize_t>(size);
}

struct Elf {
    ByteVec data;
    std::vector<Elf64_Phdr> loads;
    std::map<std::string, Elf64_Sym> exports;
    std::map<uint64_t, std::string> imports;

    void range(uint64_t at, uint64_t size) const {
        require(at <= data.size() && size <= data.size() - at, "Truncated ELF data");
    }
    template <class T>
    T get(uint64_t at) const {
        range(at, sizeof(T));
        T value;
        std::memcpy(&value, data.data() + at, sizeof(value));
        return value;
    }
    std::string string(uint64_t at, uint64_t length) const {
        range(at, length);
        auto p = reinterpret_cast<const char *>(data.data() + at);
        auto end = static_cast<const char *>(std::memchr(p, 0, length));
        require(end != nullptr, "Unterminated ELF string");
        return std::string(p, end);
    }
    explicit Elf(ByteVec bytes) : data(std::move(bytes)) {
        auto h = get<Elf64_Ehdr>(0);
        require(!std::memcmp(h.e_ident, ELFMAG, SELFMAG) && h.e_ident[EI_CLASS] == ELFCLASS64 &&
                    h.e_ident[EI_DATA] == ELFDATA2LSB && h.e_machine == EM_AARCH64 &&
                    h.e_type == ET_DYN,
                "Expected AArch64 ELF library");
        require(h.e_phentsize == sizeof(Elf64_Phdr) && h.e_phnum > 0 && h.e_phnum < 128,
                "Invalid ELF program table");
        for (unsigned i = 0; i < h.e_phnum; i++) {
            auto p = get<Elf64_Phdr>(h.e_phoff + i * sizeof(Elf64_Phdr));
            range(p.p_offset, p.p_filesz);
            if (p.p_type == PT_LOAD) {
                require(p.p_filesz <= p.p_memsz, "Invalid ELF load size");
                loads.push_back(p);
            }
        }
        require(!loads.empty() && loads[0].p_offset == 0 && loads[0].p_vaddr == 0,
                "Unsupported ELF load bias");
        require(h.e_shentsize == sizeof(Elf64_Shdr) && h.e_shnum > 0, "Missing ELF sections");
        std::vector<Elf64_Shdr> sections;
        int symbols = -1;
        for (unsigned i = 0; i < h.e_shnum; i++) {
            auto s = get<Elf64_Shdr>(h.e_shoff + i * sizeof(Elf64_Shdr));
            sections.push_back(s);
            if (s.sh_type == SHT_DYNSYM) {
                require(symbols < 0, "Multiple symbol tables");
                symbols = i;
            }
        }
        require(symbols >= 0, "Missing ELF symbols");
        auto s = sections[symbols];
        require(s.sh_link < sections.size() && s.sh_entsize == sizeof(Elf64_Sym) &&
                    s.sh_size % sizeof(Elf64_Sym) == 0,
                "Invalid symbol table");
        range(s.sh_offset, s.sh_size);
        auto strings = sections[s.sh_link];
        range(strings.sh_offset, strings.sh_size);
        std::vector<std::string> names;
        for (uint64_t at = 0; at < s.sh_size; at += sizeof(Elf64_Sym)) {
            auto sym = get<Elf64_Sym>(s.sh_offset + at);
            require(sym.st_name < strings.sh_size, "Invalid symbol name");
            auto name = string(strings.sh_offset + sym.st_name, strings.sh_size - sym.st_name);
            names.push_back(name);
            if (sym.st_shndx != SHN_UNDEF && !name.empty()) {
                require(exports.emplace(name, sym).second, "Duplicate ELF export");
            }
        }
        for (auto section : sections) {
            if (section.sh_type != SHT_RELA) continue;
            require(section.sh_entsize == sizeof(Elf64_Rela) &&
                        section.sh_size % sizeof(Elf64_Rela) == 0,
                    "Invalid relocation table");
            range(section.sh_offset, section.sh_size);
            for (uint64_t at = 0; at < section.sh_size; at += sizeof(Elf64_Rela)) {
                auto rel = get<Elf64_Rela>(section.sh_offset + at);
                if (ELF64_R_TYPE(rel.r_info) == R_AARCH64_JUMP_SLOT) {
                    auto index = ELF64_R_SYM(rel.r_info);
                    require(index < names.size(), "Invalid relocation symbol");
                    require(imports.emplace(rel.r_offset, names[index]).second, "Duplicate GOT slot");
                }
            }
        }
    }

    uint64_t file(uint64_t va, uint64_t size) const {
        for (auto s : loads) {
            if (va >= s.p_vaddr && size <= s.p_filesz && va - s.p_vaddr <= s.p_filesz - size) {
                return s.p_offset + va - s.p_vaddr;
            }
        }
        throw std::runtime_error("ELF virtual address outside file");
    }
    Elf64_Phdr executable() const {
        Elf64_Phdr found{};
        int count = 0;
        for (auto s : loads) {
            if (s.p_flags & PF_X) {
                found = s;
                count++;
            }
        }
        require(count == 1, "Expected one executable segment");
        return found;
    }
    bool code(uint64_t va, uint64_t size) const {
        auto s = executable();
        return va >= s.p_vaddr && size <= s.p_filesz && va - s.p_vaddr <= s.p_filesz - size;
    }
    uint32_t instruction(uint64_t va) const {
        require(code(va, 4), "Instruction outside code");
        return get<uint32_t>(file(va, 4));
    }
    bool matches(uint64_t va, Pattern p) const {
        if (!code(va, p.size * 4)) return false;
        auto offset = file(va, p.size * 4);
        for (size_t i = 0; i < p.size; i++) {
            auto m = mask(p.data[i], i, p.size);
            if ((get<uint32_t>(offset + 4 * i) & m) != (p.data[i] & m)) return false;
        }
        return true;
    }
    uint64_t unique(const char *label, std::initializer_list<Pattern> patterns) const {
        auto s = executable();
        std::set<uint64_t> found;
        for (auto p : patterns) {
            if (p.size < 2 || p.size * 4 > s.p_filesz) continue;
            for (uint64_t i = 0; i <= s.p_filesz - p.size * 4; i += 4) {
                if (get<uint32_t>(s.p_offset + i) != p.data[0] ||
                    get<uint32_t>(s.p_offset + i + 4) != p.data[1]) {
                    continue;
                }
                if (matches(s.p_vaddr + i, p)) found.insert(s.p_vaddr + i);
            }
        }
        require(found.size() == 1, std::string(label) + ": expected one complete match, found " +
                                       std::to_string(found.size()));
        return *found.begin();
    }
    uint64_t branch(uint64_t va, bool link) const {
        auto op = instruction(va);
        require((op & 0xfc000000U) == (link ? 0x94000000U : 0x14000000U), "Expected direct branch");
        auto target = va + (static_cast<int64_t>(static_cast<int32_t>(op << 6)) >> 4);
        require(code(target, 4), "Branch outside code");
        return target;
    }
    uint64_t plt(const char *name) const {
        auto s = executable();
        std::set<uint64_t> found;
        for (uint64_t i = 0; i + 16 <= s.p_filesz; i += 4) {
            auto va = s.p_vaddr + i;
            auto a = get<uint32_t>(s.p_offset + i);
            if ((a & 0x9f00001f) != 0x90000010) continue;
            auto b = get<uint32_t>(s.p_offset + i + 4);
            auto c = get<uint32_t>(s.p_offset + i + 8);
            auto d = get<uint32_t>(s.p_offset + i + 12);
            if ((b & 0xffc003ff) != 0xf9400211 || (c & 0xffc003ff) != 0x91000210 ||
                d != 0xd61f0220) {
                continue;
            }
            int64_t imm = ((a >> 29) & 3) | (((a >> 5) & 0x7ffff) << 2);
            if (imm & (1 << 20)) imm -= (1 << 21);
            auto got = (va & ~4095ULL) + imm * 4096 + ((b >> 10) & 4095) * 8;
            auto it = imports.find(got);
            if (it != imports.end() && it->second == name &&
                ((c >> 10) & 4095) == ((b >> 10) & 4095) * 8) {
                found.insert(va);
            }
        }
        require(found.size() == 1, std::string("PLT relocation mismatch: ") + name);
        return *found.begin();
    }
};

struct Input {
    int fd;
    uint64_t offset, length;
    struct stat state {};
    std::string path;

    explicit Input(const Mapping &map)
        : fd(open(map.path.c_str(), O_RDONLY | O_CLOEXEC)), offset(map.offset), path(map.path) {
        try {
            require(fd >= 0 && fstat(fd, &state) == 0, "Mapped APK is unavailable");
            bool same = static_cast<uint64_t>(state.st_ino) == map.inode &&
                        major(state.st_dev) == map.major && minor(state.st_dev) == map.minor;
            if (!same) {
                void *probe = mmap(nullptr, sysconf(_SC_PAGESIZE), PROT_READ, MAP_PRIVATE, fd,
                                   map.offset);
                if (probe != MAP_FAILED) {
                    uintptr_t address = reinterpret_cast<uintptr_t>(probe);
                    for (const auto &actual : mappings_from()) {
                        if (actual.start <= address && actual.end > address) {
                            same = actual.inode == map.inode && actual.major == map.major &&
                                   actual.minor == map.minor &&
                                   actual.offset + address - actual.start == map.offset;
                            break;
                        }
                    }
                    munmap(probe, sysconf(_SC_PAGESIZE));
                }
            }
            require(same, "Mapped APK replaced while process is alive: " + path);
            require(state.st_size > 0 && offset < static_cast<uint64_t>(state.st_size),
                    "Invalid mapped file size");
            length = state.st_size - offset;
        } catch (...) {
            if (fd >= 0) close(fd);
            throw;
        }
    }
    ~Input() {
        if (fd >= 0) close(fd);
    }
    void read(void *out, uint64_t at, size_t size) const {
        require(at <= length && size <= length - at, "Truncated mapped ELF");
        size_t done = 0;
        while (done < size) {
            ssize_t n = pread(fd, static_cast<char *>(out) + done, size - done,
                              offset + at + done);
            require(n > 0, "Cannot read mapped ELF");
            done += n;
        }
    }
    template <class T>
    T get(uint64_t at) const {
        T result;
        read(&result, at, sizeof(result));
        return result;
    }
    void raw(void *out, uint64_t at, size_t size) const {
        require(at <= static_cast<uint64_t>(state.st_size) &&
                    size <= static_cast<uint64_t>(state.st_size) - at,
                "Truncated APK directory");
        size_t done = 0;
        while (done < size) {
            ssize_t n = pread(fd, static_cast<char *>(out) + done, size - done, at + done);
            require(n > 0, "Cannot read APK directory");
            done += n;
        }
    }
    template <class T>
    T raw(uint64_t at) const {
        T result;
        raw(&result, at, sizeof(result));
        return result;
    }
    std::string entryName(uint64_t &entrySize) const {
        entrySize = length;
        if (path.size() >= 3 && path.compare(path.size() - 3, 3, ".so") == 0) {
            return path.substr(path.find_last_of('/') + 1);
        }
        uint64_t size = state.st_size;
        uint64_t tailSize = std::min<uint64_t>(size, 65557);
        ByteVec tail(tailSize);
        raw(tail.data(), size - tailSize, tail.size());
        uint64_t end = UINT64_MAX;
        for (int64_t i = static_cast<int64_t>(tail.size()) - 22; i >= 0; i--) {
            uint32_t magic;
            std::memcpy(&magic, tail.data() + i, 4);
            if (magic != 0x06054b50) continue;
            uint16_t comment;
            std::memcpy(&comment, tail.data() + i + 20, 2);
            if (static_cast<uint64_t>(i + 22 + comment) == tail.size()) {
                end = size - tailSize + i;
                break;
            }
        }
        require(end != UINT64_MAX, "Missing APK directory");
        auto count = raw<uint16_t>(end + 10);
        uint64_t at = raw<uint32_t>(end + 16);
        uint64_t directorySize = raw<uint32_t>(end + 12);
        require(raw<uint16_t>(end + 4) == 0 && raw<uint16_t>(end + 6) == 0 &&
                    raw<uint16_t>(end + 8) == count && at <= end && directorySize == end - at,
                "Unsupported APK directory");
        std::set<std::string> found;
        std::string selected;
        for (unsigned i = 0; i < count; i++) {
            require(at + 46 <= end && raw<uint32_t>(at) == 0x02014b50, "Invalid APK directory record");
            auto n = raw<uint16_t>(at + 28), extra = raw<uint16_t>(at + 30),
                 comment = raw<uint16_t>(at + 32);
            require(n < 4096 && at + 46 + n + extra + comment <= end, "Invalid APK entry name");
            std::string name(n, '\0');
            raw(&name[0], at + 46, n);
            if (name == "lib/arm64-v8a/libapp.so" || name == "lib/arm64-v8a/libapp_launcher.so") {
                require(found.insert(name).second, "Duplicate APK library entry");
                uint64_t local = raw<uint32_t>(at + 42);
                require(local + 30 <= size && raw<uint32_t>(local) == 0x04034b50,
                        "Invalid APK local header");
                uint64_t data = local + 30 + raw<uint16_t>(local + 26) + raw<uint16_t>(local + 28);
                if (data == offset) {
                    require(raw<uint16_t>(at + 10) == 0 && (raw<uint16_t>(at + 8) & 1) == 0,
                            "Mapped APK entry compressed or encrypted");
                    uint32_t uncompressed = raw<uint32_t>(at + 24);
                    uint64_t compressed = raw<uint32_t>(at + 20);
                    require(compressed == uncompressed && data <= size &&
                                uncompressed <= size - data,
                            "Invalid APK library size");
                    selected = name.substr(name.find_last_of('/') + 1);
                    entrySize = uncompressed;
                }
            }
            at += 46 + n + extra + comment;
        }
        require(at == end, "APK directory length mismatch");
        return selected;
    }
    std::unique_ptr<Elf> target(std::string &name) const {
        uint64_t entrySize = 0;
        name = entryName(entrySize);
        if (name != "libapp.so" && name != "libapp_launcher.so") return nullptr;
        auto h = get<Elf64_Ehdr>(0);
        if (std::memcmp(h.e_ident, ELFMAG, 4)) return nullptr;
        require(h.e_phentsize == sizeof(Elf64_Phdr) && h.e_phnum > 0 && h.e_phnum < 128,
                "Invalid mapped ELF program table");
        std::vector<Elf64_Phdr> loads;
        uint64_t extent = h.e_phoff + h.e_phnum * sizeof(Elf64_Phdr);
        for (int i = 0; i < h.e_phnum; i++) {
            auto p = get<Elf64_Phdr>(h.e_phoff + i * sizeof(Elf64_Phdr));
            if (p.p_type == PT_LOAD) loads.push_back(p);
        }
        require(h.e_shentsize == sizeof(Elf64_Shdr) && h.e_shnum > 0, "Missing mapped ELF sections");
        extent = std::max<uint64_t>(extent, static_cast<uint64_t>(h.e_shoff) +
                                                  static_cast<uint64_t>(h.e_shnum) *
                                                      sizeof(Elf64_Shdr));
        for (int i = 0; i < h.e_shnum; i++) {
            auto s = get<Elf64_Shdr>(h.e_shoff + i * sizeof(Elf64_Shdr));
            if (s.sh_type != SHT_NOBITS) {
                require(s.sh_offset <= length && s.sh_size <= length - s.sh_offset,
                        "Invalid mapped ELF section");
                extent = std::max<uint64_t>(extent, static_cast<uint64_t>(s.sh_offset) +
                                                          static_cast<uint64_t>(s.sh_size));
            }
        }
        for (auto p : loads) {
            require(p.p_offset <= length && p.p_filesz <= length - p.p_offset,
                    "Invalid mapped ELF segment");
            extent = std::max<uint64_t>(extent, static_cast<uint64_t>(p.p_offset) +
                                                     static_cast<uint64_t>(p.p_filesz));
        }
        require(extent <= entrySize && extent <= 128 * 1024 * 1024, "Oversized mapped ELF");
        ByteVec data(extent);
        read(data.data(), 0, data.size());
        return std::unique_ptr<Elf>(new Elf(std::move(data)));
    }
};

// ------------------------------------------------------------------ clone names TSV
struct FileStamp {
    dev_t device = 0;
    ino_t inode = 0;
    off_t size = 0;
    int64_t mtimeSec = 0, mtimeNsec = 0, ctimeSec = 0, ctimeNsec = 0;
    bool operator==(const FileStamp &other) const {
        return device == other.device && inode == other.inode && size == other.size &&
               mtimeSec == other.mtimeSec && mtimeNsec == other.mtimeNsec &&
               ctimeSec == other.ctimeSec && ctimeNsec == other.ctimeNsec;
    }
};

struct NameCache {
    std::mutex mutex;
    std::unordered_map<std::string, std::string> entries;
    FileStamp stamp;
    bool loaded = false;
};

NameCache g_names;

void refresh_names_locked() {
    struct stat state {};
    if (stat(TITLES_TSV_PATH, &state)) {
        if (errno == ENOENT) {
            g_names.entries.clear();
            g_names.loaded = false;
            g_names.stamp = FileStamp{};
        }
        return;
    }
    FileStamp current{state.st_dev, state.st_ino, state.st_size,
                      static_cast<int64_t>(state.st_mtim.tv_sec),
                      static_cast<int64_t>(state.st_mtim.tv_nsec),
                      static_cast<int64_t>(state.st_ctim.tv_sec),
                      static_cast<int64_t>(state.st_ctim.tv_nsec)};
    if (g_names.loaded && current == g_names.stamp) return;
    FILE *file = std::fopen(TITLES_TSV_PATH, "r");
    if (!file) return;
    std::unordered_map<std::string, std::string> next;
    char line[8192];
    while (std::fgets(line, sizeof(line), file)) {
        size_t n = std::strlen(line);
        while (n && (line[n - 1] == '\n' || line[n - 1] == '\r')) line[--n] = 0;
        char *first = std::strchr(line, '\t');
        if (!first || first == line) continue;
        char *second = std::strchr(first + 1, '\t');
        if (!second || second == first + 1) continue;
        *first = 0;
        *second++ = 0;
        char *end = nullptr;
        long parsed = std::strtol(first + 1, &end, 10);
        if (!end || *end || parsed < 0 || parsed > 100000) continue;
        size_t nameLen = std::strlen(second);
        if (!nameLen || nameLen >= 4096) continue;
        next.emplace(std::string(line) + '\t' + std::to_string(parsed), second);
    }
    std::fclose(file);
    g_names.entries.swap(next);
    g_names.stamp = current;
    g_names.loaded = true;
}

bool custom_name(const std::string &package, int32_t user, std::string &out) {
    std::lock_guard<std::mutex> guard(g_names.mutex);
    refresh_names_locked();
    auto found = g_names.entries.find(package + '\t' + std::to_string(user));
    if (found == g_names.entries.end()) return false;
    out = found->second;
    return true;
}

bool clone_user(int32_t user) {
    return user >= 991 && user <= 999;
}

// ------------------------------------------------------------------ clone icon proxies
// The launcher resolves themed icons by icon_package only. For clones with an
// independent custom icon the App assigns a tiny proxy package, writes its
// icon into the theme pack and lists "pkg<TAB>user<TAB>proxy" here. This hook
// swaps only the item's icon_package field; the launch intent is untouched.
struct IconCache {
    std::mutex mutex;
    std::unordered_map<std::string, std::string> by_key;
    std::unordered_map<std::string, std::string> proxy_to_key;
    FileStamp stamp;
    bool loaded = false;
};

IconCache g_icons;

void refresh_icons_locked() {
    struct stat state {};
    if (stat(TITLES_ICONS_TSV_PATH, &state)) {
        if (errno == ENOENT) {
            g_icons.by_key.clear();
            g_icons.proxy_to_key.clear();
            g_icons.loaded = false;
            g_icons.stamp = FileStamp{};
        }
        return;
    }
    FileStamp current{state.st_dev, state.st_ino, state.st_size,
                      static_cast<int64_t>(state.st_mtim.tv_sec),
                      static_cast<int64_t>(state.st_mtim.tv_nsec),
                      static_cast<int64_t>(state.st_ctim.tv_sec),
                      static_cast<int64_t>(state.st_ctim.tv_nsec)};
    if (g_icons.loaded && current == g_icons.stamp) return;
    FILE *file = std::fopen(TITLES_ICONS_TSV_PATH, "r");
    if (!file) return;
    std::unordered_map<std::string, std::string> next;
    std::unordered_map<std::string, std::string> reverse;
    char line[8192];
    while (std::fgets(line, sizeof(line), file)) {
        size_t n = std::strlen(line);
        while (n && (line[n - 1] == '\n' || line[n - 1] == '\r')) line[--n] = 0;
        char *first = std::strchr(line, '\t');
        if (!first || first == line) continue;
        char *second = std::strchr(first + 1, '\t');
        if (!second || second == first + 1) continue;
        *first = 0;
        *second++ = 0;
        char *end = nullptr;
        long parsed = std::strtol(first + 1, &end, 10);
        if (!end || *end || parsed < 991 || parsed > 999) continue;
        size_t proxyLen = std::strlen(second);
        if (!proxyLen || proxyLen >= 4096) continue;
        std::string proxy(second);
        std::string key = std::string(line) + '\t' + std::to_string(parsed);
        next.emplace(key, proxy);
        reverse.emplace(proxy, key);
    }
    std::fclose(file);
    g_icons.by_key.swap(next);
    g_icons.proxy_to_key.swap(reverse);
    g_icons.stamp = current;
    g_icons.loaded = true;
}

// Returns true when the icon_package is already one of our proxies. Fills in
// the real package, the clone user it belongs to and the proxy name.
bool proxy_clone_info(const std::string &package, std::string &base, int32_t &mapped_user,
                      std::string &proxy) {
    std::lock_guard<std::mutex> guard(g_icons.mutex);
    refresh_icons_locked();
    auto already = g_icons.proxy_to_key.find(package);
    if (already == g_icons.proxy_to_key.end()) return false;
    const std::string &key = already->second;
    size_t split = key.rfind('\t');
    if (split == std::string::npos || split + 1 >= key.size()) return false;
    long parsed = std::strtol(key.c_str() + split + 1, nullptr, 10);
    if (parsed < 991 || parsed > 999) return false;
    base = key.substr(0, split);
    mapped_user = static_cast<int32_t>(parsed);
    proxy = package;
    return true;
}

// Returns true when this (package, clone user) has an assigned proxy package.
bool clone_icon_info(const std::string &package, int32_t user, std::string &base,
                     std::string &proxy) {
    std::lock_guard<std::mutex> guard(g_icons.mutex);
    refresh_icons_locked();
    auto found = g_icons.by_key.find(package + '\t' + std::to_string(user));
    if (found == g_icons.by_key.end()) {
        base = package;
        proxy.clear();
        return false;
    }
    base = package;
    proxy = found->second;
    return true;
}

// ------------------------------------------------------------------ hooks
using GetText = void (*)(uint64_t *, const char *, size_t, int32_t);
using GetUser = void *(*)(void *);
using GetId = int32_t (*)(void *);
using Encode = void (*)(void *, void *);

static GetText g_getText = nullptr;
static GetUser g_getUser = nullptr;
static GetId g_getId = nullptr;
static Encode g_encode = nullptr;

static std::atomic<unsigned> g_logged_items{0};
static std::atomic<unsigned> g_logged_activities{0};

bool valid_string(const uint64_t *s, size_t bound) {
    return s[0] != UINT64_MAX && s[0] <= bound && s[2] && s[2] <= s[0] && s[1] >= 4096;
}

bool slot_replaceable(const uint8_t *slot) {
    uint64_t old[3];
    std::memcpy(old, slot, 24);
    if (old[0] == UINT64_MAX) return true;
    return old[0] <= 65536 && old[2] <= old[0] && (!old[0] || old[1] >= 4096);
}

void replace_owned(uint8_t *slot, const std::string &title, std::vector<uint64_t> &freed) {
    uint64_t old[3];
    std::memcpy(old, slot, 24);
    size_t n = title.size();
    auto data = static_cast<char *>(std::malloc(n ? n : 1));
    if (!data) return;
    std::memcpy(data, title.data(), n);
    if (old[0] != UINT64_MAX && old[0] && old[1] >= 4096 &&
        old[1] != reinterpret_cast<uint64_t>(data)) {
        bool seen = false;
        for (uint64_t pointer : freed) seen |= pointer == old[1];
        if (!seen) {
            freed.push_back(old[1]);
            std::free(reinterpret_cast<void *>(old[1]));
        }
    }
    const uint64_t out[] = {n, reinterpret_cast<uint64_t>(data), n};
    std::memcpy(slot, out, 24);
}

// Replace an Option<String>-shaped slot without freeing the old buffer. The
// icon_package string may be shared with another field, so keep it alive.
void replace_owned_keep_old(uint8_t *slot, const std::string &value) {
    size_t n = value.size();
    auto data = static_cast<char *>(std::malloc(n ? n : 1));
    if (!data) return;
    std::memcpy(data, value.data(), n);
    const uint64_t out[] = {n, reinterpret_cast<uint64_t>(data), n};
    std::memcpy(slot, out, 24);
}

void numbered_item(void *item, void *serializer) {
    try {
        auto bytes = static_cast<uint8_t *>(item);
        uint32_t tag;
        int32_t user;
        std::memcpy(&tag, bytes + 0x200, 4);
        std::memcpy(&user, bytes + 0x204, 4);
        if (tag == 1) {
            uint64_t pkg[3];
            std::memcpy(pkg, bytes + 0x60, 24);
            if (valid_string(pkg, 4096)) {
                std::string package(reinterpret_cast<const char *>(pkg[1]), pkg[2]);
                std::string base_package, proxy;
                int32_t lookup_user = user;
                bool already_proxy = proxy_clone_info(package, base_package, lookup_user, proxy);
                bool mapped = already_proxy;
                if (!already_proxy && clone_user(user)) {
                    mapped = clone_icon_info(package, user, base_package, proxy);
                    if (!mapped) base_package = package;
                }
                if (!already_proxy && !clone_user(user)) {
                    base_package = package;
                }
                if (mapped || clone_user(user)) {
                std::string title;
                if (slot_replaceable(bytes + 0x30) && slot_replaceable(bytes + 0x48) &&
                    custom_name(base_package, lookup_user, title)) {
                    std::vector<uint64_t> freed;
                    replace_owned(bytes + 0x30, title, freed);
                    replace_owned(bytes + 0x48, title, freed);
                    unsigned count = g_logged_items.fetch_add(1, std::memory_order_relaxed);
                    if (count < 16) {
                        titles_log("item title user=%d pkg=%s title=%s", lookup_user,
                                   base_package.c_str(), title.c_str());
                    }
                }
                if (mapped && !already_proxy && slot_replaceable(bytes + 0x60)) {
                    replace_owned_keep_old(bytes + 0x60, proxy);
                    unsigned count = g_logged_items.fetch_add(1, std::memory_order_relaxed);
                    if (count < 24) {
                        titles_log("item icon user=%d pkg=%s icon_pkg=%s", lookup_user,
                                   base_package.c_str(), proxy.c_str());
                    }
                }
                }
            }
        }
    } catch (...) {
    }
    g_encode(item, serializer);
}

void numbered_activity(uint64_t *out, const char *package, size_t length, int32_t resource,
                       void *info) {
    g_getText(out, package, length, resource);
    try {
        if (!info || !package || !length || length >= 4096) return;
        void *handle = g_getUser(info);
        if (!handle) return;
        int32_t user = g_getId(handle);
        if (!clone_user(user)) return;
        std::string custom;
        if (!custom_name(std::string(package, length), user, custom)) return;
        bool none = out[0] == UINT64_MAX;
        if (!none && (out[0] > 65536 || out[2] > out[0] || (out[0] && out[1] < 4096))) return;
        size_t size = custom.size();
        auto title = static_cast<char *>(std::malloc(size ? size : 1));
        if (!title) return;
        std::memcpy(title, custom.data(), size);
        if (!none && out[0] && out[1] != reinterpret_cast<uint64_t>(title)) {
            std::free(reinterpret_cast<void *>(out[1]));
        }
        out[0] = size;
        out[1] = reinterpret_cast<uint64_t>(title);
        out[2] = size;
        unsigned count = g_logged_activities.fetch_add(1, std::memory_order_relaxed);
        if (count < 16) {
            titles_log("activity title user=%d pkg=%.*s title=%s", user, (int) length, package,
                       custom.c_str());
        }
    } catch (...) {
    }
}

bool branch(uintptr_t from, uintptr_t to, uint32_t *out) {
    int64_t delta = static_cast<int64_t>(to) - static_cast<int64_t>(from);
    if ((delta & 3) || delta < -(1LL << 27) || delta >= (1LL << 27)) return false;
    *out = 0x14000000 | (static_cast<uint32_t>(delta / 4) & 0x03ffffff);
    return true;
}

struct Layout {
    uint64_t titleCall = 0, getText = 0, encode = 0, getUser = 0, getId = 0;
    uint64_t dartLabelEntry = 0, dartLabelTarget = 0;
    uint32_t titleExpected[4] = {0, 0, 0, 0};
    uint32_t encodeExpected[4] = {0, 0, 0, 0};
};

int scan_layout(uintptr_t &baseOut, uintptr_t &dartBaseOut, Layout &layoutOut, std::string &err) {
    try {
        auto maps = mappings_from();
        std::unique_ptr<Elf> native, dart;
        Mapping nativeMap{}, dartMap{};
        bool retry = false;
        for (const auto &m : maps) {
            if (m.end - m.start < sizeof(Elf64_Ehdr) || m.path.empty() || m.path[0] != '/' ||
                (m.path.find(".apk") == std::string::npos &&
                 m.path.find("libapp") == std::string::npos)) {
                continue;
            }
            uint32_t magic = 0;
            if (!safe_read_memory(m.start, &magic, sizeof(magic)) || magic != 0x464c457fU) {
                continue;
            }
            try {
                Input input(m);
                std::string name;
                auto elf = input.target(name);
                if (!elf) continue;
                if (name == "libapp_launcher.so") {
                    if (native) {
                        err = "Multiple mapped launcher libraries";
                        retry = true;
                        continue;
                    }
                    native = std::move(elf);
                    nativeMap = m;
                } else if (name == "libapp.so") {
                    if (dart) {
                        err = "Multiple mapped Dart libraries";
                        retry = true;
                        continue;
                    }
                    dart = std::move(elf);
                    dartMap = m;
                }
            } catch (const std::exception &e) {
                // Maps and APK identities can change while a module update is
                // reloading the launcher. Skip this mapping and try again.
                err = e.what();
                retry = true;
            }
        }
        if (!native || !dart || retry) return 0;  // libraries not stable yet
        auto &elf = *native;
        auto s = elf.executable();
        // Wait until the executable image is mapped as well.
        bool codeMapped = false;
        for (const auto &m : maps) {
            if (!m.executable) continue;
            uintptr_t at = nativeMap.start + s.p_vaddr;
            if (m.start <= at && m.end > at) {
                codeMapped = true;
                break;
            }
        }
        if (!codeMapped) return 0;
        auto ds = dart->executable();
        bool dartCodeMapped = false;
        for (const auto &m : maps) {
            if (!m.executable) continue;
            uintptr_t at = dartMap.start + ds.p_vaddr;
            if (m.start <= at && m.end > at) {
                dartCodeMapped = true;
                break;
            }
        }
        if (!dartCodeMapped) return 0;
        Layout l;
        l.titleCall = elf.unique("Activity label call", {pattern(iconname_titles::TITLE_CALL)}) + 20;
        l.getText = elf.branch(l.titleCall, true);
        require(elf.matches(l.getText, pattern(iconname_titles::TEXT_EARLY)) ||
                    elf.matches(l.getText, pattern(iconname_titles::TEXT_CURRENT)),
                "get_text ABI changed");
        l.encode = elf.unique("Item serializer",
                              {pattern(iconname_titles::SERIALIZER_EARLY),
                               pattern(iconname_titles::SERIALIZER_CURRENT)});
        l.getUser = elf.plt("LauncherActivityInfoInternal_get_user");
        l.getId = elf.plt("UserHandle_get_handle");
        l.dartLabelEntry = dart->unique("Dart label", {pattern(iconname_titles::LABEL_HEAD)});
        l.dartLabelTarget = dart->branch(l.dartLabelEntry + 56, false);
        require(l.dartLabelTarget == l.dartLabelEntry + 176 &&
                    dart->matches(l.dartLabelTarget, pattern(iconname_titles::LABEL_TARGET)),
                "Dart fallback control flow changed");
        for (int i = 0; i < 4; i++) {
            l.titleExpected[i] = elf.instruction(l.titleCall + i * 4);
            l.encodeExpected[i] = elf.instruction(l.encode + i * 4);
        }
        // Verify the runtime memory still contains the expected code before patching.
        // Use the fault-safe reader because the mappings can change concurrently.
        uint32_t titleNow[4], encodeNow[4], dartLabelNow = 0;
        if (!safe_read_memory(nativeMap.start + l.titleCall, titleNow, sizeof(titleNow)) ||
            !safe_read_memory(nativeMap.start + l.encode, encodeNow, sizeof(encodeNow)) ||
            !safe_read_memory(dartMap.start + l.dartLabelEntry, &dartLabelNow,
                              sizeof(dartLabelNow))) {
            err = "Mapped libraries changed";
            return 0;
        }
        require(std::memcmp(titleNow, l.titleExpected, sizeof(titleNow)) == 0,
                "Activity label call memory mismatch");
        require(std::memcmp(encodeNow, l.encodeExpected, sizeof(encodeNow)) == 0,
                "Item serializer memory mismatch");
        require(dartLabelNow == 0xaa0003e3, "Dart label entry memory mismatch");
        layoutOut = l;
        baseOut = nativeMap.start;
        dartBaseOut = dartMap.start;
        return 1;
    } catch (const std::exception &e) {
        err = e.what();
        return -1;
    }
}

bool install_runtime_titles(uintptr_t base, const Layout &layout, std::string &err) {
    try {
        uintptr_t call = base + layout.titleCall;
        uintptr_t entry = base + layout.encode;
        uint32_t titlePinned[4];
        uint32_t entryPinned[4];
        std::memcpy(titlePinned, layout.titleExpected, sizeof(titlePinned));
        std::memcpy(entryPinned, layout.encodeExpected, sizeof(entryPinned));
        uint32_t titleNow[4], entryNow[4];
        if (!safe_read_memory(call, titleNow, sizeof(titleNow)) ||
            !safe_read_memory(entry, entryNow, sizeof(entryNow))) {
            err = "Launcher mapping unavailable";
            return false;
        }
        require(std::memcmp(titleNow, titlePinned, sizeof(titleNow)) == 0,
                "Activity label call was already modified");
        require(std::memcmp(entryNow, entryPinned, sizeof(entryNow)) == 0,
                "Item serializer was already modified");
        size_t pageSize = sysconf(_SC_PAGESIZE);
        uintptr_t page = call & ~(pageSize - 1);
        uint32_t *thunk = nullptr;
        for (uintptr_t distance = pageSize; distance < 0x07000000 && !thunk;
             distance += pageSize) {
            const int signs[] = {1, -1};
            for (int sign : signs) {
                uintptr_t at = page + sign * distance;
                void *p = mmap(reinterpret_cast<void *>(at), pageSize,
                               PROT_READ | PROT_WRITE,
                               MAP_PRIVATE | MAP_ANONYMOUS | MAP_FIXED_NOREPLACE, -1, 0);
                if (p == MAP_FAILED) continue;
                if (reinterpret_cast<uintptr_t>(p) == at) {
                    thunk = static_cast<uint32_t *>(p);
                    break;
                }
                munmap(p, pageSize);
            }
        }
        if (!thunk) {
            err = "No nearby thunk page";
            return false;
        }
        // x4 = info pointer from x23; branch to numbered_activity.
        const uint32_t ops[] = {0xf94002e4, 0x58000070, 0xd61f0200, 0xd503201f};
        std::memcpy(thunk, ops, sizeof(ops));
        auto activityHook = numbered_activity;
        std::memcpy(thunk + 4, &activityHook, 8);
        // thunk+8: x16 = &numbered_item; br x16.
        thunk[8] = 0x58000050;
        thunk[9] = 0xd61f0200;
        auto itemHook = numbered_item;
        std::memcpy(thunk + 10, &itemHook, 8);
        // thunk+16: original first instruction of encode; thunk+17: branch back.
        thunk[16] = entryPinned[0];
        uint32_t redirect = 0, itemRedirect = 0;
        if (!branch(call, reinterpret_cast<uintptr_t>(thunk), &redirect) ||
            !branch(entry, reinterpret_cast<uintptr_t>(thunk + 8), &itemRedirect) ||
            !branch(reinterpret_cast<uintptr_t>(thunk + 17), entry + 4, thunk + 17)) {
            munmap(thunk, pageSize);
            err = "Branch out of range";
            return false;
        }
        redirect |= 0x80000000U;  // BL to the thunk preserves the return address.
        __builtin___clear_cache(reinterpret_cast<char *>(thunk),
                               reinterpret_cast<char *>(thunk) + 72);
        if (mprotect(thunk, pageSize, PROT_READ | PROT_EXEC) ||
            mprotect(reinterpret_cast<void *>(page), pageSize, PROT_READ | PROT_WRITE | PROT_EXEC)) {
            munmap(thunk, pageSize);
            err = "mprotect failed (thunk/call)";
            return false;
        }
        g_getText = reinterpret_cast<GetText>(base + layout.getText);
        g_getUser = reinterpret_cast<GetUser>(base + layout.getUser);
        g_getId = reinterpret_cast<GetId>(base + layout.getId);
        g_encode = reinterpret_cast<Encode>(thunk + 16);
        uintptr_t itemPage = entry & ~(pageSize - 1);
        if (mprotect(reinterpret_cast<void *>(itemPage), pageSize,
                     PROT_READ | PROT_WRITE | PROT_EXEC)) {
            mprotect(reinterpret_cast<void *>(page), pageSize, PROT_READ | PROT_EXEC);
            munmap(thunk, pageSize);
            err = "mprotect failed (serializer)";
            return false;
        }
        __atomic_store_n(reinterpret_cast<uint32_t *>(entry), itemRedirect,
                         __ATOMIC_RELEASE);
        __builtin___clear_cache(reinterpret_cast<char *>(entry),
                               reinterpret_cast<char *>(entry) + 8);
        __atomic_store_n(reinterpret_cast<uint32_t *>(call), redirect, __ATOMIC_RELEASE);
        __builtin___clear_cache(reinterpret_cast<char *>(call),
                               reinterpret_cast<char *>(call) + 8);
        mprotect(reinterpret_cast<void *>(page), pageSize, PROT_READ | PROT_EXEC);
        mprotect(reinterpret_cast<void *>(itemPage), pageSize, PROT_READ | PROT_EXEC);
        return true;
    } catch (const std::exception &e) {
        err = e.what();
        return false;
    }
}

void *nearby(uintptr_t base, size_t size) {
    uintptr_t aligned = base & ~(size - 1);
    for (uintptr_t distance = size; distance < 0x07000000; distance += size) {
        for (int sign : {1, -1}) {
            uintptr_t at = aligned + sign * distance;
            void *p = mmap(reinterpret_cast<void *>(at), size, PROT_READ | PROT_WRITE,
                           MAP_PRIVATE | MAP_ANONYMOUS | MAP_FIXED_NOREPLACE, -1, 0);
            if (p == MAP_FAILED) continue;
            if (reinterpret_cast<uintptr_t>(p) == at) return p;
            munmap(p, size);
        }
    }
    return nullptr;
}

bool prefer_clone_labels(uintptr_t base, const Layout &layout, std::string &err) {
    try {
        uintptr_t entry = base + layout.dartLabelEntry;
        const uint32_t expected = 0xaa0003e3;
        uint32_t first = 0;
        if (!safe_read_memory(entry, &first, sizeof(first))) {
            err = "Dart label mapping unavailable";
            return false;
        }
        require(first == expected, "Dart label entry was already modified");
        size_t size = sysconf(_SC_PAGESIZE);
        auto code = static_cast<uint32_t *>(nearby(entry, size));
        if (!code) {
            err = "No nearby Dart code page";
            return false;
        }
        // Check (user - 991) <= 8; clones then jump to the LauncherApps(user)
        // fallback, which our framework hooks resolve with the clone's own name.
        const uint32_t ops[] = {
            0xa9bf45f0, 0xf85303b0, 0xb841b210, 0x7200021f, 0x54000101,
            0x13017e10, 0x510f7e10, 0x7100221f, 0x54000088,
            0xa8c145f0, 0xaa1603e0, 0,
            0xa8c145f0, 0xaa0003e3, 0,
        };
        std::memcpy(code, ops, sizeof(ops));
        uint32_t redirect = 0;
        uintptr_t target = base + layout.dartLabelTarget;
        if (!branch(reinterpret_cast<uintptr_t>(code + 11), target, code + 11) ||
            !branch(reinterpret_cast<uintptr_t>(code + 14), entry + 4, code + 14) ||
            !branch(entry, reinterpret_cast<uintptr_t>(code), &redirect)) {
            munmap(code, size);
            err = "Dart label branch out of range";
            return false;
        }
        __builtin___clear_cache(reinterpret_cast<char *>(code),
                               reinterpret_cast<char *>(code) + sizeof(ops));
        uintptr_t page = entry & ~(size - 1);
        if (mprotect(code, size, PROT_READ | PROT_EXEC) ||
            mprotect(reinterpret_cast<void *>(page), size,
                     PROT_READ | PROT_WRITE | PROT_EXEC)) {
            munmap(code, size);
            err = "Dart label mprotect refused";
            return false;
        }
        __atomic_store_n(reinterpret_cast<uint32_t *>(entry), redirect, __ATOMIC_RELEASE);
        __builtin___clear_cache(reinterpret_cast<char *>(entry),
                               reinterpret_cast<char *>(entry) + 4);
        mprotect(reinterpret_cast<void *>(page), size, PROT_READ | PROT_EXEC);
        return true;
    } catch (const std::exception &e) {
        err = e.what();
        return false;
    }
}

void scan_and_install() {
    std::string err;
    for (int attempt = 0; attempt < 200; attempt++) {
        uintptr_t base = 0;
        uintptr_t dartBase = 0;
        Layout layout;
        int r = scan_layout(base, dartBase, layout, err);
        if (r < 0) {
            titles_log("scan refused: %s", err.c_str());
            return;
        }
        if (r > 0) {
            titles_log("layout base=0x%llx titleCall=0x%llx getText=0x%llx encode=0x%llx "
                       "getUser=0x%llx getId=0x%llx",
                       (unsigned long long) base, (unsigned long long) layout.titleCall,
                       (unsigned long long) layout.getText, (unsigned long long) layout.encode,
                       (unsigned long long) layout.getUser,
                       (unsigned long long) layout.getId);
            std::string dartErr;
            if (prefer_clone_labels(dartBase, layout, dartErr)) {
                titles_log("clone labels resolve through LauncherApps with actual users");
            } else {
                titles_log("Dart label patch failed: %s", dartErr.c_str());
            }
            if (install_runtime_titles(base, layout, err)) {
                titles_log("runtime titles installed");
            } else {
                titles_log("install failed: %s", err.c_str());
            }
            return;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(100));
    }
    titles_log("timed out waiting for launcher libraries%s%s",
               err.empty() ? "" : ": ", err.c_str());
}

}  // namespace

// ------------------------------------------------------------------ LSPosed native entry
typedef int (*HookFunType)(void *func, void *replace, void **backup);
typedef int (*UnhookFunType)(void *func);
typedef void (*NativeOnModuleLoaded)(const char *name, void *handle);
typedef struct {
    uint32_t version;
    HookFunType hookFunc;
    UnhookFunType unhookFunc;
} NativeAPIEntries;
typedef NativeOnModuleLoaded (*NativeInit)(const NativeAPIEntries *entries);

extern "C" __attribute__((visibility("default"))) NativeOnModuleLoaded native_init(
    const NativeAPIEntries *entries) {
    char process[256] = {0};
    int fd = open("/proc/self/cmdline", O_RDONLY | O_CLOEXEC);
    if (fd >= 0) {
        ssize_t n = read(fd, process, sizeof(process) - 1);
        close(fd);
        if (n <= 0) return nullptr;
    }
    if (std::strncmp(process, "com.miui.home", 13) != 0) return nullptr;
    titles_log("native_init version=%u", entries ? entries->version : 0U);
    std::thread([] { scan_and_install(); }).detach();
    return nullptr;
}
