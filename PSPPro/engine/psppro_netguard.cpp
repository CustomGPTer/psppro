// PSPPro network guard.
//
// PSPPro is private by design: the only network traffic allowed is between phones on the
// same local network (two-phone play over a hotspot or Wi-Fi). Every socket call made by the
// emulator engine is routed through these wrappers by the linker (-Wl,--wrap=...), so any
// attempt to reach an internet address is refused before it leaves the phone.

#include <sys/types.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <netdb.h>
#include <errno.h>
#include <string.h>
#include <atomic>
#include <android/log.h>

extern "C" {
int __real_connect(int fd, const struct sockaddr *addr, socklen_t len);
ssize_t __real_sendto(int fd, const void *buf, size_t n, int flags, const struct sockaddr *addr, socklen_t len);
ssize_t __real_sendmsg(int fd, const struct msghdr *msg, int flags);
int __real_getaddrinfo(const char *node, const char *service, const struct addrinfo *hints, struct addrinfo **res);
struct hostent *__real_gethostbyname(const char *name);
}

static std::atomic<int> g_blocked{0};

int PSPPro_BlockedNetworkAttempts() { return g_blocked.load(); }

static bool LocalV4(uint32_t hostOrder) {
	uint8_t a = hostOrder >> 24, b = (hostOrder >> 16) & 0xFF;
	if (a == 127 || a == 10 || a == 0) return true;            // loopback, private, "this network"
	if (a == 172 && b >= 16 && b <= 31) return true;          // private
	if (a == 192 && b == 168) return true;                    // private (phone hotspots)
	if (a == 169 && b == 254) return true;                    // link-local
	if (hostOrder == 0xFFFFFFFFu) return true;                // local broadcast
	if (a >= 224 && a <= 239) return true;                    // multicast stays on the local network
	return false;
}

static bool LocalAddress(const struct sockaddr *addr, socklen_t len) {
	if (!addr) return true;
	if (addr->sa_family == AF_INET && len >= (socklen_t)sizeof(sockaddr_in)) {
		return LocalV4(ntohl(((const sockaddr_in *)addr)->sin_addr.s_addr));
	}
	if (addr->sa_family == AF_INET6 && len >= (socklen_t)sizeof(sockaddr_in6)) {
		const uint8_t *b = ((const sockaddr_in6 *)addr)->sin6_addr.s6_addr;
		static const uint8_t loop[16] = {0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,1};
		static const uint8_t any[16] = {0};
		if (!memcmp(b, loop, 16) || !memcmp(b, any, 16)) return true;
		if (b[0] == 0xFE && (b[1] & 0xC0) == 0x80) return true;   // fe80::/10 link-local
		if ((b[0] & 0xFE) == 0xFC) return true;                     // fc00::/7 unique local
		if (b[0] == 0xFF) return true;                              // multicast
		static const uint8_t mapped[12] = {0,0,0,0,0,0,0,0,0,0,0xFF,0xFF};
		if (!memcmp(b, mapped, 12)) {
			uint32_t v4 = ((uint32_t)b[12] << 24) | ((uint32_t)b[13] << 16) | ((uint32_t)b[14] << 8) | b[15];
			return LocalV4(v4);
		}
		return false;
	}
	// AF_UNIX, AF_NETLINK and the like never leave the phone.
	return addr->sa_family != AF_INET && addr->sa_family != AF_INET6;
}

static void Blocked(const char *what) {
	g_blocked++;
	__android_log_print(ANDROID_LOG_WARN, "PSPProNetGuard", "Blocked %s to a non-local address", what);
}

extern "C" int __wrap_connect(int fd, const struct sockaddr *addr, socklen_t len) {
	if (!LocalAddress(addr, len)) { Blocked("connect"); errno = ENETUNREACH; return -1; }
	return __real_connect(fd, addr, len);
}

extern "C" ssize_t __wrap_sendto(int fd, const void *buf, size_t n, int flags, const struct sockaddr *addr, socklen_t len) {
	if (addr && !LocalAddress(addr, len)) { Blocked("sendto"); errno = ENETUNREACH; return -1; }
	return __real_sendto(fd, buf, n, flags, addr, len);
}

extern "C" ssize_t __wrap_sendmsg(int fd, const struct msghdr *msg, int flags) {
	if (msg && msg->msg_name && !LocalAddress((const sockaddr *)msg->msg_name, msg->msg_namelen)) {
		Blocked("sendmsg"); errno = ENETUNREACH; return -1;
	}
	return __real_sendmsg(fd, msg, flags);
}

static bool LocalName(const char *node) {
	if (!node || !*node) return true;
	if (!strcasecmp(node, "localhost")) return true;
	in_addr a4;
	if (inet_pton(AF_INET, node, &a4) == 1) return LocalV4(ntohl(a4.s_addr));
	in6_addr a6;
	if (inet_pton(AF_INET6, node, &a6) == 1) {
		sockaddr_in6 s{}; s.sin6_family = AF_INET6; s.sin6_addr = a6;
		return LocalAddress((const sockaddr *)&s, sizeof(s));
	}
	return false;  // Any host name means the internet: refused.
}

extern "C" int __wrap_getaddrinfo(const char *node, const char *service, const struct addrinfo *hints, struct addrinfo **res) {
	if (!LocalName(node)) { Blocked("name lookup"); if (res) *res = nullptr; return EAI_FAIL; }
	return __real_getaddrinfo(node, service, hints, res);
}

extern "C" struct hostent *__wrap_gethostbyname(const char *name) {
	if (!LocalName(name)) { Blocked("name lookup"); h_errno = HOST_NOT_FOUND; return nullptr; }
	return __real_gethostbyname(name);
}
