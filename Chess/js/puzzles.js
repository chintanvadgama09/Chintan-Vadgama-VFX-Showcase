/* Puzzles. Each line: position | the moves that solve it (yours and the replies, in turn) | 1 when it ends in checkmate.
   All of them were found by letting this game's engine play itself and keeping the positions with exactly one winning move.
   Sorted from easy to hard. */
(function () {
  'use strict';
  const RAW = `r1bq1b1r/ppp1np1p/4p2k/3pP1p1/3P4/2N2N2/PPPQBPPP/R4RK1 w - g6 0 12|d2g5|1
8/kp6/p2p3p/8/1P3q2/P6P/6P1/2r1R1K1 b - - 5 40|c1e1|1
8/k1p4p/p7/8/4P2Q/6P1/1q6/3n1K2 b - - 0 55|b2f2|1
r1b2k1r/2B2ppp/p7/3p4/8/2n5/P1P2PPP/4RRK1 w - - 2 18|c7d6 f8g8 e1e8|1
6k1/p2r1ppp/8/8/1P1p1P2/P1R3P1/4K3/6R1 w - - 0 35|c3c8 d7d8 c8d8|1
5k1r/1p3p1p/5B2/1PR1p1p1/1P6/3r3P/P4PBK/8 w - - 0 29|c5c8 d3d8 c8d8|1
4k2r/4p2p/2p1P1p1/3p1p2/1P3b1K/4r2P/4N3/4R3 b - - 0 38|g6g5 h4h5 e3h3|1
8/1pp3p1/4rk1p/7P/Pp1p2P1/1P1P4/2P1rPR1/3K4 b - - 10 42|e2e1 d1d2 e6e2|1
3r1b2/p1N3pk/8/4p1r1/1p2P1b1/1B5p/PPP2P1P/2R1R1K1 b - - 1 32|g4e2 g1h1 e2f3|1
1r4k1/ppp2p2/5P1R/1R6/P4KP1/P7/3r4/8 w - - 7 44|b5g5 g8f8 h6h8|1
5b2/4k3/3p4/4p2p/P6P/1B2q3/1PQ5/1K6 w - - 2 48|c2c7 e7f6 c7f7|1
4kb1r/2p2ppp/1rp5/8/4NP2/4Q3/b1P3PP/2K2B1R w - - 0 20|e4f6 e8d8 e3e8|1
r1b1kb1r/2p2pp1/p4n2/1p1N3p/1PQ1P3/q4B2/P1P2PPP/2BR1RK1 w - b6 0 17|d5c7 e8e7 c4c5|1
8/2p1kp1R/3b1B2/5qp1/4n3/6P1/1P3PP1/1Q3K2 b - - 3 34|e7f6 h7h6 f6g7|0
8/2p2pk1/3b3R/5qp1/4n3/6P1/1P3PP1/1Q2K3 b - - 3 36|f5f2 e1d1 f2d2|1
1rb1kr2/2p2p2/p2p4/1p5p/7B/PN1P1B2/1P3PPP/1R3KR1 w - - 1 25|f3c6 c8d7 b1e1|1
4kr2/6Qp/8/5p2/2B5/7q/2P2K2/8 w - - 1 49|c4b5 e8d8 g7d7|1
5r2/1p2b3/pk6/8/3rP3/P1Q1B3/KPP3PP/5B1R w - - 5 52|e3d4 e7c5 c3c5|1
r5k1/p1p2ppp/8/P2p4/5pP1/6q1/2P5/K7 b - - 2 37|g3a3 a1b1 a8b8|1
2r2k2/5p2/3p4/2bPrb2/p4p1p/PpN4P/1P1KB1P1/4RR2 b - - 22 47|c5e3 d2d1 f5c2|1
r1b3k1/5p1p/pR6/7P/1p6/r7/5PPK/3R4 w - - 2 53|d1d8 g8g7 h5h6|1
8/1pR1Qp2/3p1pk1/p6p/3p1P1K/1n1q4/6PP/5r2 b - - 9 38|f1f4 g2g4 f4g4|1
5r2/1p5k/6p1/2p1bp1p/2P1r3/1P4P1/R1RK1P1P/8 b - - 1 44|f8d8 d2c1 e4e1|1
5r2/4k1NB/7R/1p6/p7/P2R4/5P2/4K3 w - - 2 44|h6e6 e7f7 d3d7|1
4k2r/p1p2p1p/2P1pp2/5b2/1b1P4/1N5P/P4rP1/R2K1B1R b k - 0 19|f5c2 d1c1 b4a3|1
2Q1R3/r6k/pp4p1/1qb3P1/3p3p/8/1P3P1N/6K1 w - - 3 54|e8h8 h7g7 c8g8|1
3rkb1r/ppp3pp/2n1p3/4p3/4q3/3PP1B1/PPK2PPP/RQ5R b k - 2 15|e4d3 c2c1 d3d2|1
6k1/1Q2R3/p2qp1p1/8/8/5r2/5RKb/8 b - - 0 32|d6g3 g2h1 g3g1|1
r4r1k/1pp2p1p/pn2p3/4P1B1/b1P5/qN1P1N2/P4QPP/3R1BKR w - - 9 26|g5f6 h8g8 f2g3|1
1r5r/5kp1/3Q3p/2p5/3pR3/2qP2PP/P1P2P2/5RK1 w - - 2 37|d6e6 f7f8 e4f4|1
r1b4r/pq1k1pp1/2N5/P1Rp3p/5B2/7P/1PP2PP1/1K1Q4 w - - 2 32|d1d5 d7e8 d5d8|1
r1bk4/pp1B1pB1/8/8/3p4/8/q1P2PP1/1R2QKR1 w - - 0 26|e1e8 d8c7 g7e5|1
r1b2r2/1q1k2p1/p3pB2/2p4p/2BpP3/2N1n3/3K2PP/3R1R2 b - - 0 39|b7b2 d2d3 b2c2|1
4r2k/ppp3pp/3b4/4q3/8/P2Q4/1PPR1PPP/2R3K1 b - - 1 24|e5h2 g1f1 h2h1|1
r1b1k2r/ppp2ppn/4p3/3qP3/1b3P1Q/8/PPP1PBPP/R1K2B1R b - - 0 17|d5d2 c1b1 d2d1|1
K5k1/2p2ppp/8/8/5P2/8/PB3qPP/R2r4 b - - 4 30|d1d8 a8b7 f2b6|1
6k1/1ppn1p2/4p2P/2qpR3/1p3Q2/8/P1P2P2/3R2K1 w - - 1 40|f4g5 g8h7 g5g7|1
k3rbr1/p1p2ppp/Np1q4/3p4/3P2n1/PQ1PPP1P/1P3P2/1RB1R1K1 b - - 0 24|d6h2 g1f1 h2f2|1
4r1k1/2p2p2/p5p1/2P1pr2/2n4p/7P/2qBK1PQ/3R3R b - - 8 43|c2e4 d2e3 e4e3|1
3r4/p1p5/7p/P1p4k/3p1bn1/3b4/8/4K1R1 b - - 1 49|d8e8 e1d1 g4f2|1
2k1r3/ppp1B1p1/7p/5p2/4N1n1/8/PPP1KPP1/6R1 b - - 0 20|e8e7 f2f3 g4f6|0
3r3k/1p3Q1p/p7/1p2p3/3qP1r1/3N4/PPP1K2P/6R1 w - - 0 30|f7f6 h8g8 g1g4|1
8/5pR1/2p1Pk2/5P1p/8/8/4KP1r/8 w - - 1 54|g7f7 f6e5 e6e7|0
r4k2/1ppR3p/p7/2r2B2/5p1P/P1B2K2/5PP1/4R3 w - - 3 41|c3g7 f8g8 f5e6|1
6k1/1p3pp1/6q1/3r4/2R1R3/1p5r/1P3P2/4K3 b - - 1 53|g6g1 e1e2 g1d1|1
r2k4/1pp4p/p4b2/2q5/6bP/P2P1rP1/3KQP2/7R b - - 3 35|c5c3 d2d1 f3d3|1
rq5r/1pk2pQ1/p3p2p/2B1Nb2/5P2/6b1/PPP3P1/R4K1R w - - 5 29|g7f7 c7c8 f7d7|1
1k4r1/1pp3p1/p3p2p/2QbNq2/3B3R/6P1/4PP2/3RKB2 w - - 1 31|c5a7 b8c8 a7a8|1
7r/6pp/p2b4/P2k1p2/3P1r2/4K2P/RP6/3R4 b - - 1 37|h8e8 e3d3 f4d4|0
r3kb1r/1pp1pp1p/p1q1bn2/3p2p1/1n1P1B2/P1N2N2/1PPQPPPP/3RKBR1 w kq g6 0 10|f3g5 b4c2 d2c2|0
5Q2/2pb2p1/pp1r3k/3p3P/3P4/P7/1PP2PPK/8 w - - 0 40|f8h8 h6g5 h8g7|0
1k6/1pp3p1/5rb1/2P1p1r1/1P2pb2/1B6/1P2KP2/R3R3 b - - 0 37|g6h5 f2f3 h5f3|0
3b1k2/5prp/3R1p2/p2N4/P2qr3/7P/1PQ2PP1/6KR b - - 0 36|e4e1 g1h2 d4e5|0
Q7/1p4qp/1R6/3knb2/8/8/2P2P1P/5K2 b - - 8 41|f5h3 f1e2 g7g4|0
8/8/6p1/p2p4/7p/K2k4/5r2/8 b - - 3 55|d3c4 a3a4 f2a2|1
2k1rq2/1p6/4b1p1/7p/PRpNP1nP/2Q5/5PP1/4RBK1 b - - 0 33|f8f2 g1h1 f2h4|0
r5k1/p1p2ppp/1rb1p3/P2p4/8/B1Q5/2P1RPPq/5KR1 b - - 0 25|b6b1 c3e1 b1e1|0
8/pp4p1/q3k3/2rnp1P1/2P1B2p/PP5P/3QPP2/2R1K2R w K - 0 31|c4d5 e6d6 c1c5|0
2k2br1/ppp1pppp/4b3/q7/2P2Bn1/P2Q4/1P2NPPP/1R1K1B1R b - - 0 16|g4f2 d1c2 f2d3|0
r3k1r1/ppp2p1p/1q4b1/3P2p1/8/2Q1PPB1/P5PP/R3KB1R w KQq - 4 19|g3c7 e8d7 c7b6|0
3q2r1/1p2Rpnk/p1p2B1p/2P5/6P1/2Q2B1P/2P2K2/8 w - - 3 42|f3e4 g7f5 e4f5|0
1kr3r1/1p3p2/p4q1p/3pnQ2/3N4/1P4P1/2P2P2/4RRK1 b - - 2 35|f6f5 d4f5 e5f3|0
1rb1kb1r/ppp2p1p/2n2p2/4p2Q/2B5/8/PPPP1PPP/R1B1K2R w KQk - 0 12|h5f7 e8d8 f7f6|0
r1b1kb1r/ppp2ppp/3qpn2/3pn1B1/3P4/2N2N2/PPP2PPP/R2QKB1R w KQkq - 0 7|d4e5 d6b6 e5f6|0
5k1r/pp3ppp/3R4/8/b1B2r2/2K5/PPP2PPP/R7 w - - 1 26|d6d8 f8e7 d8h8|0
1q1r4/1k5p/5r2/1P6/2Q1b3/3R2P1/2P2P1P/R2K4 w - - 0 42|c4e4 b7b6 e4e3|0
8/p1pr1p2/Q3bk2/P2p4/1P1P4/4r3/RP2Nq2/K5R1 b - - 3 44|f2g1 e2g1 e3e1|1
1k6/2r3pp/8/5p1P/p2p1P2/Pn1K4/RPr5/3R4 b - - 1 43|c7c4 d1e1 b3c5|1
1rk4r/R1p3pp/2Pbp1q1/5p2/3P1B2/2Q4P/2P2PP1/5RK1 w - - 1 26|f4d6 e6e5 a7c7|0
2rq1b1r/1p1nkpp1/p1pN3p/8/2P2B1P/P2Q4/1P4P1/1RK2BR1 w - - 4 36|d3e4 d7e5 e4e5|0
1rkr4/1pp2p2/p4q1p/3p4/P4B2/2NQ2RP/1PP2P2/3R2K1 w - - 3 33|c3d5 b7b5 d5f6|0
4r1k1/1p3pp1/p6p/2pp4/8/2P5/PRP1rPPP/R5K1 b - - 5 32|e2e1 a1e1 e8e1|1
5k2/3R3P/1p3p2/1B5r/1bP5/4P3/1P4P1/1K5R w - - 1 40|h7h8q h5h8 h1h8|1
8/4R3/8/P1k5/4p3/2K4P/P1P5/8 w - - 1 53|a5a6 c5d6 e7e4|0
r4k1r/pp3pp1/q4p2/2PQ4/2P4p/5N1P/PP3PP1/3RR1K1 w - - 3 26|d5d8 a8d8 d1d8|1
8/1p3p2/p1b5/P6P/4kp2/1P6/K1P2B2/8 w - - 5 50|h5h6 e4f3 h6h7|0
1rbqk3/1pp1b3/4p1r1/N2pN1p1/3n3p/P6P/1PPB1RP1/1R3QK1 w - - 0 28|f2f8 e7f8 f1f7|1
r3kb1r/pppb1ppp/2nq1n2/3p4/3Pp3/2N1P1PP/PPPQNP2/R1B1KB1R w KQkq - 2 9|c3b5 d7e6 b5d6|0
r2q1rk1/1pp2ppp/p3p3/1b2P3/1b6/3NP3/PPP1KPPP/2RQ1B1R w - - 0 13|c2c4 b4e7 c4b5|0
6k1/pp2n3/4b2p/6pP/2P3q1/1QK1p3/P2r2P1/1R3B1R b - - 1 47|e7d5 c4d5 g4d4|1
1r4k1/2pq2p1/3p3p/3Pp3/8/r7/P1PNQP2/K4R2 b - - 16 46|a3a2 a1a2 d7a4|1
8/3r2p1/1B2r1k1/pP3bNp/2R4P/6P1/1PP1q3/2K3R1 b - - 0 40|e2e1 g1e1 e6e1|1
2rk4/1pN1Rpr1/p2B2pN/7p/7P/1P6/1PP2PP1/5RK1 w - - 2 26|h6f7 g7f7 c7e6|1
3r2k1/1p6/7p/1N1pp1p1/3p2b1/P5P1/1PP3r1/1K3RB1 b - - 3 33|g4e2 f1e1 e2b5|0
6k1/2q2pp1/2b2n1p/1p1prP2/2pQp3/p1P5/P1PRB1PK/4R3 b - - 1 48|e4e3 d2d1 e5e4|0
6k1/5pp1/2b2n2/1p1p1r1p/2pQp2q/p1P5/P1PRR1P1/3B2K1 b - - 5 52|f6g4 e2f2 h4h2|0
1r4k1/1p3p2/3p3p/p2Pp1p1/4P3/P2P4/KPq1B3/4R3 b - - 1 34|c2d2 e1h1 d2e2|0
8/p7/Pp2r3/1Bp2k2/4p3/8/1P3KP1/4R3 w - - 1 43|b5d7 f5f6 d7e6|0
5b1r/2pkppp1/p1p1b2p/4B3/3Pp3/P3P2P/1rPKBPP1/3RR3 w - - 0 21|d4d5 b2b7 d5e6|0
4r1k1/2p3p1/2Q1b3/1P2pp1p/1B1b1q2/2PP1P2/r3B3/1K6 b - - 6 35|a2a1 b1a1 f4c1|1
1kr5/1p3pRr/p2p1B1p/8/1P6/P2p1N1P/2P2PP1/6K1 b - - 0 31|d3c2 g7h7 c2c1q|0
4Rb1r/2p2ppp/p1p2nb1/3p1k2/3P1B2/2N4P/PPPK1PP1/7R w - - 0 18|e8e5 f5f4 c3e2|1
4r1k1/5p2/1p4p1/pP1B2P1/P1n2r2/4p3/2P1P1R1/4K3 b - - 2 48|c4d2 g2g1 f4a4|0
r1k1r3/1ppb2p1/p5Q1/2b5/3q4/P1N5/1P1P1PPP/1RB2RK1 b - - 8 26|d4f2 f1f2 e8e1|1
3rr3/6RR/p2pk3/3p4/P6P/2PK1p2/2P2P2/8 w - - 7 38|h7h6 e6e5 g7g5 e5f4 h6f6|1
2kr4/pppr1p1p/4q3/P2NPp2/1P5P/3Q4/8/1K1R4 b - - 0 30|d7d5 d3d5 d8d5|0
r3kb1r/1pp1nppp/2q1b3/p2p4/P3P3/3B2NP/1PPQ1PP1/R1BR2K1 w kq - 3 17|d3b5 e8c8 b5c6|0
1k4r1/1p3p2/p6N/3p4/8/1P4P1/2r2P2/4R2K b - - 0 39|g8h8 h1g2 h8h6|0
k1r2b1r/p2Rp3/7p/8/5B2/4PK2/1PP4P/2R5 w - - 0 35|c1a1 c8c7 d7c7|0
8/1ppr2pk/7p/2KN4/1P2p3/8/8/r7 b - - 1 53|d7d5 c5d5 e4e3|0
r3kb1r/ppp2ppp/2n2q2/4p3/8/3QBP2/PPP2PPP/R2K1B1R b kq - 3 12|a8d8 d1c1 d8d3|0
5r2/1kp5/4p3/1p6/7K/2B2p2/1P4r1/3R4 b - - 7 55|f8f7 d1d7 f7d7|0
3r2k1/1p3p2/1p4pR/pPrbn1P1/8/P3pP2/1RP1P1B1/5K2 b - - 3 38|e5c4 b2b3 c4d2|0
5rk1/1p3rb1/p3b3/P5p1/1Rpp2P1/4p3/2P1P1P1/1K2BB1R b - - 2 36|f7f1 h1f1 f8f1|0
8/5p2/2p1k1p1/3bB3/1QpP4/7P/1Pq3PK/8 w - - 1 49|b4d6 e6f5 d6f6 f5e4 f6f3|1
4r3/3k2p1/p4p2/2pp4/3br3/P2K2BP/1PR2PP1/1R6 b - - 3 41|c5c4 c2c4 d5c4|0
r1b1kb1r/p1p2ppp/2N5/8/3pn3/8/PPPPNPqP/R1BQKR2 b Qkq - 1 10|c8h3 e2g3 e4g3|0
8/1p1k1p2/5n1p/2b2P1q/3NP3/3pK2P/rP4R1/2B4R b - - 5 41|h5h4 e3f3 h4e4|0
1rb1kb1r/1ppqnp2/p5p1/3pn1Bp/3NP2P/2N5/PPP1BPP1/R2Q1RK1 w k - 0 13|g5f6 h8g8 f6e5|0
1rb2bk1/1p1p3p/p4B2/2pN4/6q1/2Q2N2/PPP2PPP/R5K1 w - - 0 21|f3e5 d7d6 e5g4|0
5b2/pp1kp1p1/5qN1/2rnp1P1/3nB2p/P1p4P/1PPQPP2/2R1K2R w K - 0 26|b2c3 f6g6 e4g6|0
2k2b1r/1pprnppp/p3n3/4N1P1/1B1pP3/7q/PPP2PR1/R2NQK2 b - - 7 25|e6f4 e1e2 h3g2|0
3r2r1/2p1bpp1/3p2kp/p5n1/1pKBPpB1/3P2P1/PPP3P1/4RR2 w - - 2 28|g4f5 g6h5 g3g4 h5h4 d4f2|1
5k2/1N1r4/8/3Pp3/1p1n1b2/1r6/K1bR3P/5R2 b - - 3 40|d7b7 f1f4 e5f4 d2d4 b7a7|1
3r2r1/2p2pp1/p3k3/b6p/1Nb1PP1P/P1B5/1P4PK/1R1R4 w - - 11 31|f4f5 e6e7 b4c6 e7f8 d1d8|1
Q5k1/1p1rqppp/8/3b4/1p3N2/P7/2P2PPP/6KR b - - 1 33|d7d8 a8d8 e7d8|0
r4br1/p1n1k1p1/1PBp4/3P1p2/2q1N2p/1R3Q1P/2P2PP1/3R2K1 w - f6 0 32|f3f5 c4c6 d5c6|0
1r3r1k/R7/2p5/Q3p2p/P1B2ppq/8/1P3PPP/4K1R1 w - - 0 42|a5e5 h4f6 e5h5 f6h6 h5h6|1
5r2/2pBk1p1/2n5/1pq2PP1/5R2/PQ1Rr2P/1PP5/7K b - - 5 41|e3e1 h1g2 c5g1 g2f3 c6e5|1
6r1/2p1k3/Bp3p2/8/P3pb1K/8/2r3b1/R5R1 b - - 1 46|f4g3 h4h5 g2f3 h5h6 c2h2|1
1rbqkb1r/ppp2ppp/2n5/3Np2Q/2B1N3/8/PPPP1PPP/R1B1K2R w KQk - 5 10|d5f6 d8f6 e4f6|0
6r1/1pk2p1p/1q3r2/1p1p1p2/8/PRP2K1P/1P2B2R/8 b - - 3 41|f5f4 e2b5 b6e3|1
r4br1/p1n2kp1/1PBp4/3P1p2/7p/1R5P/2qNQPP1/3R2K1 w - - 2 34|b6c7 c2d1 e2d1|0
1rb1k3/1pp5/p3p3/4B1Q1/8/2N2B2/PPP2P2/5K2 w - - 1 27|f3h5 e8d7 g5g7 d7c6 g7c7|1
r6r/pp1k1ppp/8/2q5/1n1p1B2/6QP/1P2PPP1/1K3BR1 b - - 4 25|c5c2 b1a1 c2d1 f4c1 d1c1|1
8/4N3/5R2/2Pp3p/3Kpp2/4P3/4k3/8 w - - 2 53|c5c6 f4e3 e7d5|0
3r2k1/p1p2p1p/4b3/2p5/4pB2/P2q3P/3N1PP1/4K2R b - - 0 26|e6c4 d2c4 d3d1|1
3k3r/2p1bpp1/2P1p3/4P3/qP6/2B5/5PBP/4Q1K1 w - - 1 43|e1d2 d8c8 d2d7 c8b8 d7e7|0
8/2p2p2/4pk1p/p2p4/2b1nP2/P3P2P/2P1N1P1/1rB1K2R b - - 8 33|c4e2 e1e2 e4g3 e2d3 g3h1|0
8/2p2p2/7p/p2pk3/P1b1n2P/4P3/2P1N1P1/1rB1K2R b - - 4 38|c4e2 e1e2 e4g3 e2d3 g3h1|0
3q1b1r/1pNkpppp/1rn1bn2/p2p2N1/3P1B2/P6P/1PP1PPP1/R2QKB1R w KQ - 1 10|c7e6 f7e6 g5f7 d8e8 f7h8|0
5r2/1p3p2/p1k5/4pP1P/3bN1p1/P7/KP1r4/5B1R b - - 0 41|d2b2 a2a1 b2h2 a1b1 h2h1|0
1r6/4kp2/1p4p1/pP1B1nP1/r7/4p3/2P1P3/5KR1 b - - 1 54|f5h4 d5a2 a4a2 g1g3 a2a1|1
r1b1r1k1/1pp2pp1/3p1b1p/3Pp3/p3P3/P2QPN1P/1qPN2P1/R3R1K1 w - - 0 22|e1b1 b2a1 b1a1|0
1r6/1pp1k1b1/p2r1p1p/4p3/2Q1P3/8/P4PbP/R1K5 b - - 2 31|d6c6 c4c6 b7c6|0
r1r5/pQp2kb1/4pq2/3pp1p1/6P1/P1N5/1PP1P1P1/R5KR w - - 3 21|a1f1 f6f1 g1f1|0
3k3r/3b1pp1/3B4/1B2R2p/1p6/5PP1/PPP2P2/R5K1 w - - 6 30|d6e7 d8c7 e5c5 c7b7 b5d7|0
5k2/1p3n1p/4p3/3p1p2/3P2pP/3KP3/1q3PP1/7R b - - 3 39|e6e5 e3e4 e5d4 e4d5 f7e5|1
r1kr4/1p3ppp/2pp4/p2P1PP1/6n1/PPN2q2/1PQ5/3RK3 b - - 1 37|f3g3 e1f1 g4e3 f1e2 e3c2|0
3rr1k1/1pQ2pbp/p7/5p2/PqPp4/3P1K2/1P3PPP/R4BR1 b - - 0 23|g7e5 c7d8 e8d8|0
r1bq3r/ppppkppp/3b1n2/1N6/3QP3/5P2/PPP2P1P/R1B1KB1R w KQ - 3 9|e4e5 d6e5 d4e5|0
rnb2rk1/1p1p4/1B1N4/p2P3R/2B5/2P5/PP3P1P/R4K2 w - - 0 39|b6d4 f8f2 f1f2|0
1rbq1rk1/1ppp1ppp/p2b1n2/6B1/4P3/2NQ1N2/PPP2PPP/R4RK1 w - - 1 10|e4e5 d6e5 f3e5|0
2r5/2p2ppk/p6p/1P5P/5P2/6q1/1PPpK1P1/R4R2 b - - 0 34|c8e8 e2d2 g3e3 d2d1 e8d8|1
R4b1r/2Nkp1pp/2r4n/3p4/Qp1P1B2/8/1P4PP/5BKR w - - 3 29|a8d8 d7d8 a4a8 d8d7 a8e8|1
1r1qr1k1/2p2pp1/p7/3pP2p/2p5/b1P1PbP1/PBPQNP1P/RK2R3 b - - 2 27|b8b2 b1c1 b2b1 c1b1 d8b8|1
1rb2b1r/1ppk2pp/p7/3NQp2/3P4/4B2P/PPq2PPK/R6R b - - 4 18|f8d6 d5b6 c7b6 e5d6 d7d6|0
8/2r5/3bp3/1Q1p1p2/p3kP2/P3P3/1P2N3/3R1K2 w - - 1 35|b5d3 e4f3 e3e4 f3g4 d3g3 g4h5 g3g5|1
5rk1/p1p3pp/3pp1q1/1Bb1p3/4P3/2Q5/PP1PK1PP/n1B2R2 b - - 11 21|g6g2 e2e1 f8f1 b5f1 g2f2 e1d1 f2f1|1
3r4/1p2kppp/p1p5/4n3/4P2P/1N6/P1q2PP1/R3RK2 b - - 1 28|e5g4 f1g1 c2f2 g1h1 f2h4|0
3r4/2p3p1/2b1k3/4P1r1/p1pp1K2/P7/1PP5/3RR3 b - - 1 48|g5g2 d1d4 d8f8 f4e3 f8f3|1
5r2/2p5/pb2p2r/3kp1p1/2R1N2p/3KPP1P/P5P1/1R6 w - - 3 44|b1c1 h6g6 c4c5 b6c5 c1c5|1
r5k1/1pp2p2/6p1/p2P3p/1n2qP2/3B4/PP6/1K2Q2R b - - 4 38|e4d3 b1a1 b4c2 a1b1 c2e1 b1c1 d3c2|1
3r1r2/1p2b3/p7/2k5/4PB2/P4Q2/KPP3PP/5B1R w - - 1 50|f3c3 c5b6 f4e3 d8d4 e3d4 e7c5 c3c5|1
r2r2k1/6p1/1q3p2/3RB1Qp/p7/5P2/PP4PP/1K1R4 w - - 0 37|e5f6 b6f6 d5d8 a8d8 d1d8|0
r4rk1/1p4pp/p7/1b1n4/4B2q/P4PP1/3R4/2B1KR2 b - - 0 25|h4e4 e1f2 e4f3 f2g1 f3g3 d2g2 f8f1|1
3r2k1/5pp1/8/3pp2P/4p3/P1Q1Pq2/1PPK1P2/3R4 b - - 5 36|d5d4 e3d4 d8d4 c3d4 e5d4|0
4k2r/2Bb1pp1/r3pn1p/3p4/8/4P3/Pb3PPP/R2K1B1R b k - 0 16|d7a4 d1d2 f6e4 d2e1 b2c3 e1e2 c3a1|0
r1kr4/1p3ppp/2pp4/p2P1PPq/6n1/PPN2R2/1P1Q2P1/3R2K1 b - - 2 33|h5h2 g1f1 h2h1 f1e2 h1g2 e2d3 g2f3|0
r3k3/1p1q1p2/1b1p2P1/3ppQ2/p3Pp2/P1NP4/1PK1RPPr/6R1 w - - 0 31|g6g7 d7f5 g7g8q e8d7 g8a8|0
2r1kb1r/1pp1nppp/p1n1q3/7b/P3P3/K1NPP2P/1PP3P1/R3QB1R b k - 3 21|e7d5 b2b4 f8b4 a3b2 b4c3 e1c3 d5c3|0
8/8/p3R3/P4p2/2p1k3/4p3/1r6/4K3 b - - 1 50|e4f3 e6d6 c4c3 e1d1 e3e2 d1c1 e2e1q|0
r1k2b1r/pppbpppp/2q5/8/4N3/P3B3/1PPQPPPP/1K1R1B1R w - - 0 15|e4c5 e7e5 d2d7 c6d7 c5d7|0
1r4b1/2p1bpp1/5k1p/2P2P1P/r2PB1P1/P1B1P3/1P1K4/4R2R w - - 3 52|g4g5 f6g5 e1g1 g5f6 d4d5 a4d4 c3d4|1
rqr3k1/ppp2pp1/4p2p/2QpNn2/3P4/4P2P/PP1B1PP1/2RR2K1 w - - 12 23|e5d7 b7b6 c5c6 f5e7 d7b8 e7c6 b8c6|0
3r1k1r/1pp4p/2n1pN2/p7/3P4/2P1Q2P/P1P2P1q/1K2R1R1 w - - 0 30|e3e6 h2g1 f6d7 d8d7 e6e8 f8g7 e8d7|0
3r2kr/2R2p2/R6p/2p5/P2pP3/5PK1/6P1/8 b - - 2 33|d4d3 a6b6 d3d2 b6b1 d2d1q b1d1 d8d1|0
2r1r3/1pp3p1/p1bkpq2/Q2pRB2/3P4/P7/1PP1RPPP/6K1 w - - 3 24|a5c5 d6d7 e5d5 c6d5 c5d5 d7e7 e2e6 e7f8 e6f6|0`;
  /** a short name for a position, so your progress survives when puzzles are added */
  const name = (s) => { let h = 5381; for (let i = 0; i < s.length; i++) h = ((h * 33) ^ s.charCodeAt(i)) >>> 0; return h.toString(36); };
  const ALL = RAW.split('\n').map((l, i) => { const [f, m, mate] = l.split('|'); return { f, m, mate: mate === '1', n: (m.split(' ').length + 1) / 2, my: f.split(' ')[1], id: name(f), n0: i + 1 }; });
  /** the same puzzle for everybody on the same day. The step shares no factor with the number of puzzles, so none repeats before all have been used. */
  function daily(t = Date.now()) {
    const d = new Date(t), day = Math.round(Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / 864e5), gcd = (a, b) => (b ? gcd(b, a % b) : a), list = ALL.filter((p) => p.n > 1);
    let step = 47; while (gcd(step, list.length) !== 1) step++;
    return list[(day * step) % list.length];
  }
  /** the easiest one you have not solved; when all are solved, any other */
  function next(done, after) {
    const had = new Set(done), left = ALL.filter((p) => !had.has(p.id) && p.id !== after);
    if (left.length) return left[0];
    const rest = ALL.filter((p) => p.id !== after);
    return rest[(Math.random() * rest.length) | 0];
  }
  /** a run for the Rush: random, and slowly getting harder */
  const rush = () => ALL.map((p, i) => [i + Math.random() * ALL.length * 0.45, p]).sort((a, b) => a[0] - b[0]).map((x) => x[1]).filter((p, i, l) => Math.random() < 0.75 || i > l.length - 20);
  window.Puzzles = { ALL, daily, next, rush };
})();
