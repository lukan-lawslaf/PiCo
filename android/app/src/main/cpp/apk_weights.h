#pragma once
#include <string>
#include <sys/types.h>
namespace pico {
int open_weight(const std::string& filename, off64_t& offset, size_t& length);
}
