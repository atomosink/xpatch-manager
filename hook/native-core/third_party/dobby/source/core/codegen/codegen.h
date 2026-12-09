/* Dobby - https://github.com/jmpews/Dobby */
/* Copyright (c) jmpews and Dobby contributors */
/* Licensed under the Apache License, Version 2.0 */
/* See LICENSE in the Dobby source tree for the full text. */

#ifndef CORE_CODEGEN_H
#define CORE_CODEGEN_H

#include "core/assembler/assembler.h"

using namespace zz;

class CodeGenBase {
public:
  CodeGenBase(AssemblerBase *assembler) : assembler_(assembler) {
  }

protected:
  AssemblerBase *assembler_;
};

#endif