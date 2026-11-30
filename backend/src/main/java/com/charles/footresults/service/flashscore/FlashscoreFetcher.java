package com.charles.footresults.service.flashscore;

import java.io.IOException;

/** Lecture d'une page publique FlashScore (interface pour pouvoir tester l'import sans reseau). */
public interface FlashscoreFetcher {

    String fetch(String url) throws IOException, InterruptedException;
}
