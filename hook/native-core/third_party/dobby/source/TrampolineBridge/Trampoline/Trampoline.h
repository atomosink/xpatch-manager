/* Dobby - https://github.com/jmpews/Dobby */
/* Copyright (c) jmpews and Dobby contributors */
/* Licensed under the Apache License, Version 2.0 */
/* See LICENSE in the Dobby source tree for the full text. */

#pragma once

#include "MemoryAllocator/AssemblyCodeBuilder.h"

CodeBufferBase *GenerateNormalTrampolineBuffer(addr_t from, addr_t to);