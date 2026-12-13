cmake_minimum_required(VERSION 3.22.1)
project(appstudio_native_probe C)

add_executable(appstudio_probe probe.c)

# Package Manager extracts native-library entries by the lib*.so naming
# convention. This is intentionally an executable (ET_DYN/PIE), not a
# shared library, despite the .so suffix.
set_target_properties(appstudio_probe PROPERTIES
    PREFIX ""
    OUTPUT_NAME "libappstudio_probe"
    SUFFIX ".so"
)

target_compile_options(appstudio_probe PRIVATE
    -Wall
    -Wextra
    -Werror
    -fPIE
)
target_link_options(appstudio_probe PRIVATE -pie)
