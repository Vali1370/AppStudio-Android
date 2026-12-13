#include <stdio.h>
#include <sys/utsname.h>
#include <unistd.h>

int main(void) {
    struct utsname system_info;
    if (uname(&system_info) != 0) {
        perror("uname");
        return 2;
    }

    printf("APPSTUDIO_NATIVE_PROBE_OK\n");
    printf("abi=%s\n", system_info.machine);
    printf("pid=%ld\n", (long)getpid());
    printf("uid=%ld\n", (long)getuid());
    fflush(stdout);
    return 0;
}
