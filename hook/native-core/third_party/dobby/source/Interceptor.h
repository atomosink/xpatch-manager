/* Dobby - https://github.com/jmpews/Dobby */
/* Copyright (c) jmpews and Dobby contributors */
/* Licensed under the Apache License, Version 2.0 */
/* See LICENSE in the Dobby source tree for the full text. */

#pragma once

#include "dobby_internal.h"
#include "InterceptEntry.h"

class Interceptor {
public:
  static Interceptor *SharedInstance();

public:
  InterceptEntry *find(addr_t addr);

  void remove(addr_t addr);

  void add(InterceptEntry *entry);

  const InterceptEntry *getEntry(int i);

  int count();

private:
  static Interceptor *instance;

  tinystl::vector<InterceptEntry *> entries;
};