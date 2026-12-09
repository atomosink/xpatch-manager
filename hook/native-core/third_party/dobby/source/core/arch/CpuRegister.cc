/* Dobby - https://github.com/jmpews/Dobby */
/* Copyright (c) jmpews and Dobby contributors */
/* Licensed under the Apache License, Version 2.0 */
/* See LICENSE in the Dobby source tree for the full text. */


#include "CpuRegister.h"

constexpr RegisterBase RegisterBase::from_code(int code) {
  return RegisterBase{code};
}

constexpr RegisterBase RegisterBase::no_reg() {
  return RegisterBase{0};
}