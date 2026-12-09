/* Dobby - https://github.com/jmpews/Dobby */
/* Copyright (c) jmpews and Dobby contributors */
/* Licensed under the Apache License, Version 2.0 */
/* See LICENSE in the Dobby source tree for the full text. */

#pragma once

#include "dobby_internal.h"

#include "InterceptRouting/RoutingPlugin/RoutingPlugin.h"

class NearBranchTrampolinePlugin : public RoutingPluginInterface {
  bool Prepare(InterceptRouting *routing) {
    return false;
  };

  bool Active(InterceptRouting *routing);

  bool GenerateTrampolineBuffer(InterceptRouting *routing, addr_t src, addr_t dst);
};
