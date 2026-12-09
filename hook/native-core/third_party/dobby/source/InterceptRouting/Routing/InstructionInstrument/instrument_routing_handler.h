/* Dobby - https://github.com/jmpews/Dobby */
/* Copyright (c) jmpews and Dobby contributors */
/* Licensed under the Apache License, Version 2.0 */
/* See LICENSE in the Dobby source tree for the full text. */

#pragma once

#include "dobby_internal.h"

extern "C" {
void instrument_routing_dispatch(InterceptEntry *entry, DobbyRegisterContext *ctx);
}