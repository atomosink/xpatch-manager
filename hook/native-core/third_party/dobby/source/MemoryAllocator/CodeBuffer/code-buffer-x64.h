/* Dobby - https://github.com/jmpews/Dobby */
/* Copyright (c) jmpews and Dobby contributors */
/* Licensed under the Apache License, Version 2.0 */
/* See LICENSE in the Dobby source tree for the full text. */

#ifndef CODE_BUFFER_X64_H
#define CODE_BUFFER_X64_H

#include "MemoryAllocator/CodeBuffer/CodeBufferBase.h"

class CodeBuffer : public CodeBufferBase {
public:
  CodeBuffer() : CodeBufferBase() {
  }

public:
  void FixBindLabel(int offset, int32_t disp) {
    Store(offset, disp);
  }
};

#endif