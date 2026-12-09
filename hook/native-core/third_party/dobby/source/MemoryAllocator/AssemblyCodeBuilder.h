/* Dobby - https://github.com/jmpews/Dobby */
/* Copyright (c) jmpews and Dobby contributors */
/* Licensed under the Apache License, Version 2.0 */
/* See LICENSE in the Dobby source tree for the full text. */

#pragma once

#include "PlatformUnifiedInterface/MemoryAllocator.h"

#include "core/assembler/assembler.h"

using namespace zz;

using AssemblyCode = CodeMemBlock;

class AssemblyCodeBuilder {
public:
  static AssemblyCode *FinalizeFromTurboAssembler(AssemblerBase *assembler);
};
