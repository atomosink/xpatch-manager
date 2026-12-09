/* Dobby - https://github.com/jmpews/Dobby */
/* Copyright (c) jmpews and Dobby contributors */
/* Licensed under the Apache License, Version 2.0 */
/* See LICENSE in the Dobby source tree for the full text. */

#include "dobby_internal.h"

void GenRelocateCode(void *buffer, CodeMemBlock *origin, CodeMemBlock *relocated, bool branch);

void GenRelocateCodeAndBranch(void *buffer, CodeMemBlock *origin, CodeMemBlock *relocated);
