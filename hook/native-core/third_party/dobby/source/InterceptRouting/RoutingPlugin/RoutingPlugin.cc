/* Dobby - https://github.com/jmpews/Dobby */
/* Copyright (c) jmpews and Dobby contributors */
/* Licensed under the Apache License, Version 2.0 */
/* See LICENSE in the Dobby source tree for the full text. */

#include "InterceptRouting/RoutingPlugin/RoutingPlugin.h"

std::vector<RoutingPluginInterface *> RoutingPluginManager::plugins;

RoutingPluginInterface *RoutingPluginManager::near_branch_trampoline = NULL;

void RoutingPluginManager::registerPlugin(const char *name, RoutingPluginInterface *plugin) {
  DLOG(0, "register %s plugin", name);

  RoutingPluginManager::plugins.push_back(plugin);
}
